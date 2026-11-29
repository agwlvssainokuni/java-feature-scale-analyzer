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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.scan.Module.BuildSystem;
import cherry.fsa.testing.InputFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** 列挙のテスト（u1 の BR2.1・BR2.2、u4 の BR1・BR2、functional-spec.md 6 のフィクスチャ）。 */
class DefaultProjectScannerTest {

    private final ProjectScanner scanner = new DefaultProjectScanner();

    @TempDir
    Path temp;

    private Path write(Path root, String relative) throws IOException {
        return write(root, relative, "class X {}\n");
    }

    private Path write(Path root, String relative, String content) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private Path fixture(String name) throws IOException {
        return InputFixtures.copy(name, temp.resolve("project"));
    }

    private static ScanRequest request(Path root, List<String> modules, List<String> excludeModules) {
        return new ScanRequest(root, modules, excludeModules, List.of(), false);
    }

    private static List<String> paths(ScanResult result) {
        return result.sourceFiles().stream().map(SourceFile::relativePath).toList();
    }

    private static List<String> moduleOfEachFile(ScanResult result) {
        return result.sourceFiles().stream()
                .map(f -> f.relativePath() + " @ " + f.modulePath())
                .toList();
    }

    private static List<DiagnosticKind> kinds(ScanResult result) {
        return result.diagnostics().stream().map(Diagnostic::kind).toList();
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** 記号リンクを作る。Windows のときだけ、作れなければ理由を残してテストを飛ばす（Linux と macOS では失敗にする）。 */
    private static void symlink(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            if (isWindows()) {
                Assumptions.abort("この Windows の環境では記号リンクを作れないため飛ばす: " + e);
            }
            throw e;
        }
    }

    // ---- u1 から引き継いだもの（u4 で、SINGLE_MODULE の INFO と除外の決まりが足された） ----

    @Test
    void excludesBuildTargetAndSrcTest() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/main/java/a/A.java");
        write(root, "build/generated/G.java");
        write(root, "sub/target/T.java");
        write(root, "src/test/java/a/ATest.java");
        write(root, "src/main/resources/readme.txt");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("src/main/java/a/A.java");
        assertThat(result.modules()).containsExactly(new Module(".", Module.BuildSystem.NONE, Set.of(), false));
        assertThat(result.sourceFiles().getFirst().absolutePath()).isAbsolute().exists();
        // u4：sub はモジュールではないので、sub/target は「モジュールの直下のビルドの出力」ではなく、EXCLUDED_BY_DEFAULT を残す
        assertThat(result.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.EXCLUDED_BY_DEFAULT)
                .extracting(Diagnostic::relativePath)
                .containsExactly("sub/target");
    }

    @Test
    void pathsUseSlashAndAreSorted() throws IOException {
        Path root = temp.resolve("project");
        write(root, "b/Z.java");
        write(root, "a/b/C.java");
        write(root, "a/B.java");
        write(root, "a-x/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("a-x/A.java", "a/B.java", "a/b/C.java", "b/Z.java");
        assertThat(paths(result)).allSatisfy(p -> assertThat(p).doesNotContain("\\"));
    }

    @Test
    void includeTestsKeepsSrcTest() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/test/java/a/ATest.java");

        ScanResult result = scanner.scan(new ScanRequest(root, List.of(), List.of(), List.of(), true));

        assertThat(paths(result)).containsExactly("src/test/java/a/ATest.java");
        assertThat(result.sourceFiles().getFirst().isTestCode()).isTrue();
    }

    @Test
    void missingRootIsInputError() {
        assertThatThrownBy(() -> scanner.scan(ScanRequest.of(temp.resolve("nothing"))))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.item()).isEqualTo("--project-root");
                    assertThat(e.reason()).contains("存在しません");
                    assertThat(e.fix()).isNotBlank();
                });
    }

    @Test
    void fileAsRootIsInputError() throws IOException {
        Path file = write(temp, "A.java");

        assertThatThrownBy(() -> scanner.scan(ScanRequest.of(file)))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("ディレクトリではありません"));
    }

    @Test
    void doesNotFollowSymlinkOutsideRoot() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/A.java");
        Path outside = temp.resolve("outside");
        write(outside, "Secret.java");
        symlink(root.resolve("src/link"), outside);

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("src/A.java");
        // u4：ビルド定義がないので SINGLE_MODULE の INFO も残る（記号リンクの診断は1件のまま）
        assertThat(result.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.SYMLINK_SKIPPED)
                .singleElement()
                .satisfies(d -> assertThat(d.relativePath()).isEqualTo("src/link"));
    }

    @Test
    @Timeout(10)
    void stopsOnSymlinkCycle() throws IOException {
        Path root = temp.resolve("project");
        write(root, "a/A.java");
        symlink(root.resolve("a/loop"), root.resolve("a"));

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("a/A.java");
        // u4：SINGLE_MODULE の INFO が足された
        assertThat(kinds(result)).containsOnly(DiagnosticKind.SYMLINK_SKIPPED, DiagnosticKind.SINGLE_MODULE);
    }

    // ---- u4：モジュールの検出と選択（FR1.1、BR1.1〜BR1.6） ----

    @Test
    void mavenModulesAreDetectedNestedAndFilesBelongToTheDeepestModule() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("maven-multi")));

        assertThat(result.modules())
                .containsExactly(
                        Module.of(".", Set.of(BuildSystem.MAVEN), false),
                        Module.of("core", Set.of(BuildSystem.MAVEN), false),
                        Module.of("web", Set.of(BuildSystem.MAVEN), false),
                        Module.of("web/api", Set.of(BuildSystem.MAVEN), false));
        assertThat(moduleOfEachFile(result))
                .containsExactly(
                        "core/src/main/java/com/example/core/CoreService.java @ core",
                        "scripts/Gen.java @ .",
                        "web/api/src/main/java/com/example/api/ApiController.java @ web/api",
                        "web/src/main/java/com/example/web/WebController.java @ web");
        // web/pom.xml の <module>missing</module> は警告して外す。<profiles> の modules は読まない
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.MODULE_NOT_FOUND);
            assertThat(d.relativePath()).isEqualTo("web/pom.xml");
            assertThat(d.line()).isEqualTo(13);
            assertThat(d.message()).contains("missing");
        });
    }

    @Test
    void excludeModuleAlsoExcludesNestedModules() throws IOException {
        ScanResult result = scanner.scan(request(fixture("maven-multi"), List.of(), List.of("web")));

        assertThat(result.modules())
                .extracting(Module::modulePath, Module::excluded)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(".", false),
                        org.assertj.core.groups.Tuple.tuple("core", false),
                        org.assertj.core.groups.Tuple.tuple("web", true),
                        org.assertj.core.groups.Tuple.tuple("web/api", true));
        assertThat(paths(result))
                .containsExactly("core/src/main/java/com/example/core/CoreService.java", "scripts/Gen.java");
    }

    @Test
    void moduleSelectsTheModuleAndNestedModulesOnly() throws IOException {
        ScanResult result = scanner.scan(request(fixture("maven-multi"), List.of("web"), List.of("web/api")));

        assertThat(paths(result)).containsExactly("web/src/main/java/com/example/web/WebController.java");
        assertThat(scanner.scan(request(temp.resolve("project"), List.of("."), List.of()))
                        .sourceFiles())
                .hasSize(4);
    }

    @Test
    void unknownModuleNameIsInputErrorListingFoundModules() throws IOException {
        Path root = fixture("maven-multi");

        assertThatThrownBy(() -> scanner.scan(request(root, List.of("webb"), List.of("cor"))))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.problems()).extracting(p -> p.item()).containsExactly("--module", "--exclude-module");
                    assertThat(e.reason()).contains("webb");
                    assertThat(e.fix()).contains("., core, web, web/api");
                });
    }

    @Test
    void gradleKotlinIncludesWithIntermediateProject() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("gradle-multi/kts")));

        assertThat(result.modules()).extracting(Module::modulePath).containsExactly(".", "core", "web", "web/api");
        assertThat(result.modules())
                .allSatisfy(m -> assertThat(m.buildSystems()).containsExactly(BuildSystem.GRADLE));
        assertThat(moduleOfEachFile(result))
                .containsExactly(
                        "core/src/main/java/com/example/core/CoreService.java @ core",
                        "web/api/src/main/java/com/example/api/ApiController.java @ web/api",
                        "web/src/main/java/com/example/web/WebController.java @ web");
        // 文字列の中の // と、コメントの中の include を読み違えない
        assertThat(result.diagnostics()).isEmpty();
    }

    @Test
    void gradleGroovyVariableIncludeWarnsOnceAndContinues() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("gradle-multi/groovy")));

        assertThat(result.modules()).extracting(Module::modulePath).containsExactly(".", "core");
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.MODULE_DETECTION_INCOMPLETE);
            assertThat(d.relativePath()).isEqualTo("settings.gradle");
            assertThat(d.line()).isEqualTo(6);
        });
        assertThat(moduleOfEachFile(result)).contains("web/src/main/java/com/example/web/WebController.java @ .");
    }

    @Test
    void plainDirectoryIsOneModuleWithSingleModuleInfo() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("plain")));

        assertThat(result.modules()).containsExactly(new Module(".", BuildSystem.NONE, Set.of(), false));
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.SINGLE_MODULE);
            assertThat(d.message()).contains("no build definition");
        });
    }

    @Test
    void buildDefinitionWithoutSubmodulesIsSingleModuleWithAnotherMessage() throws IOException {
        Path root = temp.resolve("project");
        write(root, "pom.xml", "<project><artifactId>a</artifactId></project>");
        write(root, "src/main/java/a/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(result.modules()).containsExactly(Module.of(".", Set.of(BuildSystem.MAVEN), false));
        assertThat(result.diagnostics())
                .singleElement()
                .satisfies(d -> assertThat(d.message()).contains("declares no submodules"));
    }

    @Test
    void mavenAndGradleModulesInTheSameDirectoryAreMerged() throws IOException {
        Path root = temp.resolve("project");
        write(root, "pom.xml", "<project><modules><module>core</module></modules></project>");
        write(root, "core/pom.xml", "<project/>");
        write(root, "settings.gradle", "include 'core'\n");
        write(root, "core/src/main/java/a/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(result.modules().get(1)).satisfies(m -> {
            assertThat(m.modulePath()).isEqualTo("core");
            assertThat(m.buildSystems()).containsExactly(BuildSystem.MAVEN, BuildSystem.GRADLE);
            assertThat(m.buildSystem()).isEqualTo(BuildSystem.MAVEN);
        });
    }

    @Test
    void modulesOutsideTheRootAreSkippedWithWarnings() throws IOException {
        Path root = temp.resolve("project");
        Path outside = temp.resolve("outside");
        write(outside, "pom.xml", "<project/>");
        write(outside, "src/Secret.java");
        write(root, "pom.xml", """
                <project><modules>
                  <module>../outside</module>
                  <module>%s</module>
                  <module>link</module>
                  <module>.</module>
                </modules></project>
                """.formatted(outside.toAbsolutePath()));
        symlink(root.resolve("link"), outside);
        write(root, "src/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(result.modules()).extracting(Module::modulePath).containsExactly(".");
        assertThat(result.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.MODULE_NOT_FOUND)
                .extracting(Diagnostic::line)
                .containsExactly(2, 3, 4);
        assertThat(paths(result)).containsExactly("src/A.java");
    }

    @Test
    void gradleIncludePointingOutsideOrMissingIsSkipped() throws IOException {
        Path root = temp.resolve("project");
        write(root, "settings.gradle.kts", "include(\"../outside\", \"missing:deep\", \"core\")\n");
        write(root, "core/src/main/java/a/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(result.modules()).extracting(Module::modulePath).containsExactly(".", "core");
        // missing が無ければ missing/deep も無いので、missing/deep の警告は出さない
        assertThat(result.diagnostics())
                .allSatisfy(d -> assertThat(d.kind()).isEqualTo(DiagnosticKind.MODULE_NOT_FOUND))
                .extracting(Diagnostic::message)
                .satisfiesExactly(
                        m -> assertThat(m).contains("'../outside'"),
                        m -> assertThat(m).contains("'missing'"));
    }

    @Test
    void brokenPomIsInputError() throws IOException {
        Path root = temp.resolve("project");
        write(root, "pom.xml", "<project><modules>\n");

        assertThatThrownBy(() -> scanner.scan(ScanRequest.of(root)))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.item()).isEqualTo("pom.xml"));
    }

    // ---- u4：除外とテストコード（FR1.5、BR2.1〜BR2.3） ----

    @Test
    void testCodeAndGeneratedCodeAreExcludedByDefault() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("test-and-generated")));

        assertThat(paths(result)).containsExactly("src/main/java/com/example/gen/Main.java");
        // ルートのモジュールの直下の build/ はビルドの出力なので、EXCLUDED_BY_DEFAULT を残さない
        assertThat(kinds(result)).containsExactly(DiagnosticKind.SINGLE_MODULE);
    }

    @Test
    void includeTestsAddsTestCodeButNotGeneratedCode() throws IOException {
        Path root = fixture("test-and-generated");

        ScanResult result = scanner.scan(new ScanRequest(root, List.of(), List.of(), List.of(), true));

        assertThat(result.sourceFiles())
                .extracting(SourceFile::relativePath, SourceFile::isTestCode)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                                "src/integrationTest/java/com/example/gen/MainIT.java", true),
                        org.assertj.core.groups.Tuple.tuple("src/main/java/com/example/gen/Main.java", false),
                        org.assertj.core.groups.Tuple.tuple("src/test/java/com/example/gen/MainTest.java", true),
                        org.assertj.core.groups.Tuple.tuple(
                                "src/testFixtures/java/com/example/gen/MainFixture.java", true));
    }

    @Test
    void buildPackageIsExcludedByDefaultWithInfo() throws IOException {
        ScanResult result = scanner.scan(ScanRequest.of(fixture("build-package")));

        assertThat(paths(result)).containsExactly("src/main/java/com/example/App.java");
        assertThat(result.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.EXCLUDED_BY_DEFAULT)
                .singleElement()
                .satisfies(d -> assertThat(d.relativePath()).isEqualTo("src/main/java/com/example/build"));
    }

    @Test
    void extraExcludePatternsAreAddedToTheDefaults() throws IOException {
        Path root = fixture("maven-multi");

        ScanResult result = scanner.scan(
                new ScanRequest(root, List.of(), List.of(), List.of("**/api/**", "scripts/*.java"), false));

        assertThat(paths(result))
                .containsExactly(
                        "core/src/main/java/com/example/core/CoreService.java",
                        "web/src/main/java/com/example/web/WebController.java");
        assertThatThrownBy(
                        () -> scanner.scan(new ScanRequest(root, List.of(), List.of(), List.of("a/[b]", "{x}"), false)))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.problems()).hasSize(2);
                    assertThat(e.item()).isEqualTo("--exclude");
                });
    }

    @Test
    void sameRealFileIsListedOnce() throws IOException {
        Path root = temp.resolve("project");
        Path file = write(root, "src/a/A.java");
        symlink(root.resolve("src/b"), root.resolve("src/a"));
        symlink(root.resolve("src/z.java"), file);

        ScanResult result = scanner.scan(ScanRequest.of(root));

        // 辞書順に辿って最初に見つけた src/a/A.java だけ（src/b は辿ったディレクトリ、src/z.java は同じファイル）
        assertThat(paths(result)).containsExactly("src/a/A.java");
    }
}
