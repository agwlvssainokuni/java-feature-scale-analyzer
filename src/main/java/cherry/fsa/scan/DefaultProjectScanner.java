/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.scan;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 既定の列挙の実装（BR2.1・BR2.2、NFR5.6）。
 *
 * <p>対象ルートを1つのモジュールとし、.java を列挙する。{@code build}・{@code target} のディレクトリと {@code src/test} の下は外す。記号リンクは、実際のパスが対象ルートの外なら辿らない。循環は、辿った実際のパスを覚えて止める。
 */
final class DefaultProjectScanner implements ProjectScanner {

    private static final Logger LOG = LoggerFactory.getLogger(DefaultProjectScanner.class);

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of("build", "target");

    @Override
    public ScanResult scan(ScanRequest request) {
        if (!request.modules().isEmpty()
                || !request.excludeModules().isEmpty()
                || !request.excludePatterns().isEmpty()) {
            throw new FsaInternalException("module selection and exclude patterns are not supported until u4");
        }
        Path root = request.projectRoot();
        if (!Files.exists(root)) {
            throw new FsaInputException(
                    root, null, "--project-root", "対象ルートが存在しません。", "解析するプロジェクトのディレクトリを --project-root に指定してください。");
        }
        if (!Files.isDirectory(root)) {
            throw new FsaInputException(
                    root,
                    null,
                    "--project-root",
                    "対象ルートがディレクトリではありません。",
                    "解析するプロジェクトのディレクトリを --project-root に指定してください。");
        }
        Path realRoot;
        try {
            realRoot = root.toRealPath();
        } catch (IOException e) {
            throw new FsaInputException(
                    root,
                    null,
                    "--project-root",
                    "対象ルートを読めません（" + e.getMessage() + "）。",
                    "ディレクトリの読み取りの権限を確かめてください。",
                    e);
        }

        Walker walker = new Walker(realRoot, request.includeTests());
        walker.visitDirectory(realRoot, "");
        List<SourceFile> files = new ArrayList<>(walker.files);
        files.sort(Comparator.comparing(SourceFile::relativePath));
        LOG.debug("scanned {} source files under {}", files.size(), realRoot);
        return new ScanResult(List.of(new Module(Module.ROOT, Module.BuildSystem.NONE)), files, walker.diagnostics);
    }

    private static final class Walker {

        private final Path realRoot;
        private final boolean includeTests;
        private final Set<Path> visitedDirectories = new HashSet<>();
        private final List<SourceFile> files = new ArrayList<>();
        private final List<Diagnostic> diagnostics = new ArrayList<>();

        Walker(Path realRoot, boolean includeTests) {
            this.realRoot = realRoot;
            this.includeTests = includeTests;
        }

        void visitDirectory(Path realDirectory, String relativeDirectory) {
            if (!visitedDirectories.add(realDirectory)) {
                skip(relativeDirectory, "symbolic link cycle: " + realDirectory);
                return;
            }
            List<Path> entries = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(realDirectory)) {
                stream.forEach(entries::add);
            } catch (IOException e) {
                throw new UncheckedIOException("cannot list directory: " + realDirectory, e);
            }
            entries.sort(Comparator.comparing(p -> p.getFileName().toString()));
            for (Path entry : entries) {
                String name = entry.getFileName().toString();
                String relative = relativeDirectory.isEmpty() ? name : relativeDirectory + "/" + name;
                Path target = entry;
                if (Files.isSymbolicLink(entry)) {
                    try {
                        target = entry.toRealPath();
                    } catch (IOException e) {
                        skip(relative, "broken symbolic link: " + e.getMessage());
                        continue;
                    }
                    if (!target.startsWith(realRoot)) {
                        skip(relative, "symbolic link points outside the project root: " + target);
                        continue;
                    }
                }
                if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
                    if (isExcludedDirectory(name, relative)) {
                        continue;
                    }
                    visitDirectory(target, relative);
                } else if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".java")) {
                    files.add(new SourceFile(relative, Module.ROOT, false, target));
                }
            }
        }

        private boolean isExcludedDirectory(String name, String relative) {
            if (EXCLUDED_DIRECTORIES.contains(name)) {
                return true;
            }
            return !includeTests && (relative.equals("src/test") || relative.endsWith("/src/test"));
        }

        private void skip(String relative, String message) {
            LOG.debug("skipped {}: {}", relative, message);
            diagnostics.add(Diagnostic.info(DiagnosticKind.SYMLINK_SKIPPED, relative, null, message));
        }
    }
}
