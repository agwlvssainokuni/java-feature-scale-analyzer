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
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.Glob;
import cherry.fsa.core.InputProblem;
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
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 既定の列挙の実装（BR1・BR2、NFR5.6）。
 *
 * <ul>
 *   <li>モジュールは {@link ModuleResolver} がビルド定義を読むだけで検出し、選択と除外を当てる（Maven も Gradle も実行しない）
 *   <li>除外の glob は、既定の {@code **}&#47;build&#47;{@code **}・{@code **}&#47;target&#47;{@code **} に、指定したものを足す。当たるディレクトリは辿らない
 *   <li>各ファイルは、含む最も深いモジュールに属させる。外したモジュールのファイルは列挙しない
 *   <li>テストコード（モジュールの {@code src/test*}・{@code src/*Test}）は {@code includeTests} のときだけ列挙する
 *   <li>記号リンクは、実際のパスが対象ルートの外なら辿らない。循環は、辿った実際のパスを覚えて止める。実際のパスが同じファイルは1回だけ列挙する
 * </ul>
 */
final class DefaultProjectScanner implements ProjectScanner {

    private static final Logger LOG = LoggerFactory.getLogger(DefaultProjectScanner.class);

    /** 既定の除外のパターン（BR2.1。指定で消すことはできない）。 */
    static final List<String> DEFAULT_EXCLUDES = List.of("**/build/**", "**/target/**");

    private static final Set<String> BUILD_OUTPUT_DIRECTORIES = Set.of("build", "target");

    @Override
    public ScanResult scan(ScanRequest request) {
        Path realRoot = realRoot(request.projectRoot());
        List<Glob> defaults = DEFAULT_EXCLUDES.stream().map(Glob::compile).toList();
        List<Glob> extra = compile(request.excludePatterns());
        ModuleResolver.Resolution resolution =
                ModuleResolver.resolve(realRoot, request.modules(), request.excludeModules());

        Walker walker = new Walker(realRoot, request.includeTests(), resolution.modules(), defaults, extra);
        walker.visitDirectory(realRoot, "");
        List<SourceFile> files = new ArrayList<>(walker.files);
        files.sort(Comparator.comparing(SourceFile::relativePath));
        List<Diagnostic> diagnostics = new ArrayList<>(resolution.diagnostics());
        diagnostics.addAll(walker.diagnostics);
        LOG.debug(
                "scanned {} source files in {} modules under {}",
                files.size(),
                resolution.modules().size(),
                realRoot);
        return new ScanResult(resolution.modules(), files, diagnostics);
    }

    private static Path realRoot(Path root) {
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
        try {
            return root.toRealPath();
        } catch (IOException e) {
            throw new FsaInputException(
                    root,
                    null,
                    "--project-root",
                    "対象ルートを読めません（" + e.getClass().getSimpleName() + "）。",
                    "ディレクトリの読み取りの権限を確かめてください。",
                    e);
        }
    }

    /** 指定した除外の glob を読む。書き方の誤りは、まとめて入力の誤りにする。 */
    static List<Glob> compile(List<String> patterns) {
        List<Glob> globs = new ArrayList<>();
        List<InputProblem> problems = new ArrayList<>();
        for (String pattern : patterns) {
            try {
                globs.add(Glob.compile(pattern));
            } catch (IllegalArgumentException e) {
                problems.add(new InputProblem(
                        null,
                        null,
                        "--exclude",
                        "除外のパターン「" + DisplayText.quote(pattern) + "」の書き方が正しくありません。",
                        "対象ルートからの相対パスを / 区切りで書き、使えるのは **・*・? だけです（例：**/generated/**）。"));
            }
        }
        if (!problems.isEmpty()) {
            throw FsaInputException.of(problems);
        }
        return globs;
    }

    private static final class Walker {

        private final Path realRoot;
        private final boolean includeTests;
        private final List<Module> modules;
        private final Set<String> modulePaths = new HashSet<>();
        private final List<Glob> defaults;
        private final List<Glob> extra;
        private final Set<Path> visitedDirectories = new HashSet<>();
        private final Set<Path> visitedFiles = new HashSet<>();
        private final List<SourceFile> files = new ArrayList<>();
        private final List<Diagnostic> diagnostics = new ArrayList<>();

        Walker(Path realRoot, boolean includeTests, List<Module> modules, List<Glob> defaults, List<Glob> extra) {
            this.realRoot = realRoot;
            this.includeTests = includeTests;
            // 深いモジュールを先に見る（最も深いモジュールへの帰属。BR1.4）
            this.modules = modules.stream()
                    .sorted(Comparator.comparingInt((Module m) -> m.modulePath().length())
                            .reversed())
                    .toList();
            modules.forEach(m -> modulePaths.add(m.modulePath()));
            this.defaults = defaults;
            this.extra = extra;
        }

        void visitDirectory(Path realDirectory, String relativeDirectory) {
            if (!visitedDirectories.add(realDirectory)) {
                skip(relativeDirectory, "symbolic link cycle");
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
                        skip(relative, "broken symbolic link: " + e.getClass().getSimpleName());
                        continue;
                    }
                    if (!target.startsWith(realRoot)) {
                        skip(relative, "symbolic link points outside the project root");
                        continue;
                    }
                }
                if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
                    if (!isExcludedDirectory(target, relative)) {
                        visitDirectory(target, relative);
                    }
                } else if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) && name.endsWith(".java")) {
                    visitFile(target, relative);
                }
            }
        }

        private boolean isExcludedDirectory(Path realDirectory, String relative) {
            if (extra.stream().anyMatch(g -> g.matches(relative))) {
                return true;
            }
            if (defaults.stream().anyMatch(g -> g.matches(relative))) {
                if (!isModuleBuildOutput(relative) && containsJava(realDirectory)) {
                    diagnostics.add(Diagnostic.info(
                            DiagnosticKind.EXCLUDED_BY_DEFAULT,
                            relative,
                            null,
                            "a directory with .java files was excluded by the default patterns " + DEFAULT_EXCLUDES));
                }
                return true;
            }
            if (!includeTests) {
                Module module = moduleOf(relative);
                return module != null && isTestDirectory(withinModule(module, relative) + "/");
            }
            return false;
        }

        /** モジュールの直下の build/・target/（ビルドの出力）か。 */
        private boolean isModuleBuildOutput(String relative) {
            int slash = relative.lastIndexOf('/');
            String parent = slash < 0 ? Module.ROOT : relative.substring(0, slash);
            String name = relative.substring(slash + 1);
            return BUILD_OUTPUT_DIRECTORIES.contains(name) && modulePaths.contains(parent);
        }

        private static boolean containsJava(Path directory) {
            try (Stream<Path> walk = Files.walk(directory)) {
                return walk.anyMatch(p -> p.getFileName().toString().endsWith(".java") && Files.isRegularFile(p));
            } catch (IOException | UncheckedIOException e) {
                LOG.debug("cannot look into {}: {}", directory, e.toString());
                return false;
            }
        }

        private void visitFile(Path target, String relative) {
            if (extra.stream().anyMatch(g -> g.matches(relative))
                    || defaults.stream().anyMatch(g -> g.matches(relative))) {
                return;
            }
            Module module = moduleOf(relative);
            if (module == null || module.excluded()) {
                return;
            }
            boolean isTest = isTestDirectory(withinModule(module, relative));
            if (isTest && !includeTests) {
                return;
            }
            if (!visitedFiles.add(target)) {
                LOG.debug("skipped {}: the same file was already listed", relative);
                return;
            }
            files.add(new SourceFile(relative, module.modulePath(), isTest, target));
        }

        /** 相対パスを含む最も深いモジュール。 */
        private @Nullable Module moduleOf(String relative) {
            for (Module module : modules) {
                if (module.modulePath().equals(Module.ROOT) || relative.startsWith(module.modulePath() + "/")) {
                    return module;
                }
            }
            return null;
        }

        private static String withinModule(Module module, String relative) {
            return module.modulePath().equals(Module.ROOT)
                    ? relative
                    : relative.substring(module.modulePath().length() + 1);
        }

        /** モジュールのディレクトリからの相対パスが src/&lt;名前&gt;/ で始まり、名前が test で始まるか Test で終わるか（BR2.2）。 */
        private static boolean isTestDirectory(String withinModule) {
            if (!withinModule.startsWith("src/")) {
                return false;
            }
            int end = withinModule.indexOf('/', 4);
            if (end < 0) {
                return false;
            }
            String name = withinModule.substring(4, end);
            return name.startsWith("test") || name.endsWith("Test");
        }

        private void skip(String relative, String message) {
            LOG.debug("skipped {}: {}", relative, message);
            diagnostics.add(Diagnostic.info(DiagnosticKind.SYMLINK_SKIPPED, relative, null, message));
        }
    }
}
