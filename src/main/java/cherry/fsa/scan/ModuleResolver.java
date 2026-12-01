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
import cherry.fsa.core.InputProblem;
import cherry.fsa.scan.Module.BuildSystem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ビルド定義からモジュールを検出し、選択と除外を当てる（BR1.1〜BR1.6、NFR4.1、security-design.md 5）。
 *
 * <p>モジュールの値（{@code <module>}・{@code include}）は、対象ルートの実際のパス（{@code toRealPath}）で内外を判定する。絶対パス・{@code ../}・外を指す記号リンクはどれも外れ、MODULE_NOT_FOUND の警告になる。
 */
final class ModuleResolver {

    private static final Logger LOG = LoggerFactory.getLogger(ModuleResolver.class);

    private static final String POM = "pom.xml";
    private static final List<String> GRADLE_SETTINGS = List.of("settings.gradle.kts", "settings.gradle");

    /**
     * 検出と選択の結果。
     *
     * @param modules モジュール（modulePath の辞書順。{@code "."} を必ず含み、外したモジュールも excluded = true で含む）
     * @param diagnostics 診断（MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE）
     */
    record Resolution(List<Module> modules, List<Diagnostic> diagnostics) {
        Resolution {
            modules = List.copyOf(modules);
            diagnostics = List.copyOf(diagnostics);
        }
    }

    private final Path realRoot;
    private final Map<String, EnumSet<BuildSystem>> found = new TreeMap<>();
    private final List<Diagnostic> diagnostics = new ArrayList<>();

    private ModuleResolver(Path realRoot) {
        this.realRoot = realRoot;
        found.put(Module.ROOT, EnumSet.noneOf(BuildSystem.class));
    }

    /**
     * モジュールを検出して選ぶ。
     *
     * @param realRoot 対象ルートの実際のパス
     * @param selected {@code --module} の名前（空ならすべて）
     * @param excludedNames {@code --exclude-module} の名前
     * @return モジュールと診断
     * @throws FsaInputException ビルド定義を読めない・検出されていないモジュールの名前を指したとき
     */
    static Resolution resolve(Path realRoot, List<String> selected, List<String> excludedNames) {
        ModuleResolver resolver = new ModuleResolver(realRoot);
        resolver.detectMaven();
        resolver.detectGradle();
        resolver.singleModuleInfo();
        List<InputProblem> problems = new ArrayList<>();
        resolver.checkNames(selected, "--module", problems);
        resolver.checkNames(excludedNames, "--exclude-module", problems);
        if (!problems.isEmpty()) {
            throw FsaInputException.of(problems);
        }
        List<Module> modules = new ArrayList<>();
        for (Map.Entry<String, EnumSet<BuildSystem>> entry : resolver.found.entrySet()) {
            String path = entry.getKey();
            boolean included = selected.isEmpty() || selected.stream().anyMatch(s -> contains(s, path));
            boolean excluded = !included || excludedNames.stream().anyMatch(e -> contains(e, path));
            modules.add(Module.of(path, entry.getValue(), excluded));
        }
        LOG.debug("resolved modules {}", modules);
        return new Resolution(modules, resolver.diagnostics);
    }

    /** {@code parent} のモジュールか、その下の入れ子のモジュールか（{@code "."} はすべてを含む）。 */
    static boolean contains(String parent, String path) {
        return parent.equals(Module.ROOT) || path.equals(parent) || path.startsWith(parent + "/");
    }

    /** pom.xml の modules を、子の pom.xml まで入れ子にたどる（BR1.2）。一度たどったディレクトリは二度たどらない。 */
    private void detectMaven() {
        Path rootPom = realRoot.resolve(POM);
        if (!Files.isRegularFile(rootPom)) {
            return;
        }
        // ルートのモジュールはコンストラクタで必ず入れてある
        Objects.requireNonNull(found.get(Module.ROOT)).add(BuildSystem.MAVEN);
        Set<Path> visited = new HashSet<>();
        visited.add(realRoot);
        Deque<Path> queue = new ArrayDeque<>();
        queue.add(realRoot);
        while (!queue.isEmpty()) {
            Path directory = queue.removeFirst();
            Path pom = directory.resolve(POM);
            String pomRelative = relative(pom);
            for (MavenModuleReader.ModuleEntry entry : MavenModuleReader.read(pom, pomRelative)) {
                Optional<Path> module = mavenModuleDirectory(directory, entry, pomRelative);
                if (module.isPresent() && visited.add(module.get())) {
                    found.computeIfAbsent(relative(module.get()), k -> EnumSet.noneOf(BuildSystem.class))
                            .add(BuildSystem.MAVEN);
                    queue.addLast(module.get());
                }
            }
        }
    }

    private Optional<Path> mavenModuleDirectory(
            Path directory, MavenModuleReader.ModuleEntry entry, String pomRelative) {
        Path target;
        try {
            target = directory.resolve(entry.value()).normalize();
        } catch (InvalidPathException e) {
            notFound(pomRelative, entry.line(), entry.value(), "not a valid path");
            return Optional.empty();
        }
        if (Files.isRegularFile(target) && target.getFileName() != null) {
            // 値が pom.xml のファイルを指すときは、そのディレクトリをモジュールにする（絶対パスのファイルなので親は必ずある）
            target = Objects.requireNonNull(target.getParent());
        }
        Optional<Path> real = inside(target);
        if (real.isEmpty()) {
            notFound(pomRelative, entry.line(), entry.value(), "outside the project root or missing");
            return Optional.empty();
        }
        if (!Files.isRegularFile(real.get().resolve(POM))) {
            notFound(pomRelative, entry.line(), entry.value(), "no pom.xml in the module directory");
            return Optional.empty();
        }
        return real;
    }

    /** settings.gradle(.kts) の include の文字列を拾う（BR1.3）。拾えない書き方があれば、ファイルにつき警告を1件残す。 */
    private void detectGradle() {
        for (String name : GRADLE_SETTINGS) {
            Path settings = realRoot.resolve(name);
            if (!Files.isRegularFile(settings)) {
                continue;
            }
            Objects.requireNonNull(found.get(Module.ROOT)).add(BuildSystem.GRADLE);
            GradleSettingsReader.Result result = GradleSettingsReader.read(settings, name);
            if (result.incomplete()) {
                diagnostics.add(Diagnostic.warning(
                        DiagnosticKind.MODULE_DETECTION_INCOMPLETE,
                        name,
                        result.incompleteLine(),
                        "some includes could not be read (non-literal arguments, includeBuild, projectDir or"
                                + " unreadable bytes); continued with the literal includes only"));
            }
            Set<String> missing = new HashSet<>();
            for (String modulePath : result.modulePaths()) {
                if (missing.stream().anyMatch(m -> modulePath.startsWith(m + "/"))) {
                    continue;
                }
                Optional<Path> real = inside(realRoot.resolve(modulePath).normalize());
                if (real.isEmpty() || !Files.isDirectory(real.get())) {
                    missing.add(modulePath);
                    notFound(name, null, modulePath, "outside the project root or missing");
                    continue;
                }
                String relative = relative(real.get());
                if (!relative.equals(Module.ROOT)) {
                    found.computeIfAbsent(relative, k -> EnumSet.noneOf(BuildSystem.class))
                            .add(BuildSystem.GRADLE);
                }
            }
        }
    }

    /** 実際のパスにして、対象ルートの中にあれば返す。 */
    private Optional<Path> inside(Path path) {
        try {
            if (!Files.exists(path)) {
                return Optional.empty();
            }
            Path real = path.toRealPath();
            return real.startsWith(realRoot) ? Optional.of(real) : Optional.empty();
        } catch (IOException | SecurityException e) {
            LOG.debug("cannot resolve {}: {}", path, e.toString());
            return Optional.empty();
        }
    }

    private void notFound(String buildFile, @Nullable Integer line, String value, String why) {
        diagnostics.add(Diagnostic.warning(
                DiagnosticKind.MODULE_NOT_FOUND,
                buildFile,
                line,
                "module '" + DisplayText.quote(value) + "' was skipped: " + why));
    }

    private void singleModuleInfo() {
        if (found.size() != 1) {
            return;
        }
        boolean noBuildFile = Objects.requireNonNull(found.get(Module.ROOT)).isEmpty();
        diagnostics.add(Diagnostic.info(
                DiagnosticKind.SINGLE_MODULE,
                null,
                null,
                noBuildFile
                        ? "no build definition (pom.xml, settings.gradle(.kts)) was found; the project root was treated"
                                + " as a single module"
                        : "the build definition declares no submodules; the project root was treated as a single"
                                + " module"));
    }

    private void checkNames(List<String> names, String option, List<InputProblem> problems) {
        for (String name : names) {
            if (!found.containsKey(name)) {
                problems.add(new InputProblem(
                        null,
                        null,
                        option,
                        "モジュール「" + DisplayText.quote(name) + "」は検出されていません。",
                        "見つかったモジュールの名前（対象ルートからのディレクトリの相対パス）を指定してください："
                                + DisplayText.quote(String.join(", ", found.keySet()))));
            }
        }
    }

    /** 対象ルートからの相対パス（{@code /} 区切り。ルートは {@code "."}）。 */
    private String relative(Path real) {
        Path relative = realRoot.relativize(real);
        if (relative.toString().isEmpty()) {
            return Module.ROOT;
        }
        List<String> segments = new ArrayList<>();
        relative.forEach(p -> segments.add(p.toString()));
        return String.join("/", segments);
    }
}
