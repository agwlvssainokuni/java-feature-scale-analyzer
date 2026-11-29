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
package cherry.fsa.cli;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.EffectiveSettings.Command;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 依存 JAR の場所の展開のテスト（BR5.5、NFR4.3、functional-spec.md 6 の classpath）。 */
class ClasspathExpanderTest {

    @TempDir
    Path temp;

    private Path file(String relative) throws IOException {
        Path path = temp.resolve(relative);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "x");
        return path;
    }

    private static ClasspathExpander.Entry entry(Path path) {
        return new ClasspathExpander.Entry(path, null, null, "--classpath");
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    @Test
    void directoryGivesItsDirectJarsInNameOrderOnly() throws IOException {
        file("libs/b.jar");
        file("libs/A.JAR");
        file("libs/readme.txt");
        file("libs/nested/c.jar");
        Path libs = temp.resolve("libs");

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(entry(libs)));

        assertThat(result.jars()).containsExactly(libs.resolve("A.JAR"), libs.resolve("b.jar"));
        assertThat(result.problems()).isEmpty();
        assertThat(result.diagnostics()).isEmpty();
    }

    @Test
    void jarFilesAreKeptInOrderAndDuplicatesAreDropped() throws IOException {
        Path one = file("one.jar");
        Path two = file("lib/two.jar");

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(
                entry(two),
                entry(one),
                entry(temp.resolve("lib")),
                entry(temp.resolve("lib/../one.jar").normalize())));

        assertThat(result.jars()).containsExactly(two, one);
    }

    @Test
    void missingPathOrNonJarFileIsInputError() throws IOException {
        Path text = file("notes.txt");

        ClasspathExpander.Result result =
                ClasspathExpander.expand(List.of(entry(temp.resolve("none.jar")), entry(text)));

        assertThat(result.problems())
                .extracting(InputProblem::reason)
                .satisfiesExactly(
                        r -> assertThat(r).contains("ありません"), r -> assertThat(r).contains("JAR のファイルではありません"));
    }

    @Test
    void moreJarsThanTheLimitIsInputError() throws IOException {
        for (int i = 0; i <= ClasspathExpander.MAX_JARS; i++) {
            file(String.format(Locale.ROOT, "many/j%04d.jar", i));
        }

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(entry(temp.resolve("many"))));

        assertThat(result.jars()).hasSize(ClasspathExpander.MAX_JARS + 1);
        assertThat(result.problems()).singleElement().satisfies(p -> {
            assertThat(p.item()).isEqualTo("--classpath");
            assertThat(p.reason()).contains("1001 本").contains("1000 本");
        });
    }

    @Test
    void jarsUpToTheLimitAreAccepted() throws IOException {
        Path a = file("a.jar");
        Path b = file("b.jar");

        // 中身は 1 バイトずつ（合計 2 バイト）。上限ちょうどは通り、超えれば入力の誤り
        assertThat(ClasspathExpander.expand(List.of(entry(a), entry(b)), 2, 2).problems())
                .isEmpty();
        assertThat(ClasspathExpander.expand(List.of(entry(a), entry(b)), 1, 100).problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("2 本"));
    }

    @Test
    void totalSizeOverTheLimitIsInputError() throws IOException {
        Path a = file("a.jar");
        Path b = file("b.jar");

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(entry(a), entry(b)), 10, 1);

        assertThat(result.problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("合計が 2 バイト").contains("上限の 1 バイト"));
        assertThat(ClasspathExpander.MAX_TOTAL_BYTES).isEqualTo(4L * 1024 * 1024 * 1024);
    }

    @Test
    void emptyDirectoryIsAWarning() throws IOException {
        file("empty/readme.txt");

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(entry(temp.resolve("empty"))));

        assertThat(result.jars()).isEmpty();
        assertThat(result.diagnostics())
                .extracting(Diagnostic::kind)
                .containsExactly(DiagnosticKind.CLASSPATH_EMPTY_DIRECTORY);
    }

    @Test
    void symlinkPointingOutsideTheDirectoryIsSkipped() throws IOException {
        Path outside = file("elsewhere/secret.jar");
        Path inside = file("libs/real.jar");
        Path link = temp.resolve("libs/link.jar");
        try {
            Files.createSymbolicLink(link, outside);
            Files.createSymbolicLink(temp.resolve("libs/same.jar"), inside);
        } catch (IOException | UnsupportedOperationException e) {
            if (isWindows()) {
                Assumptions.abort("この Windows の環境では記号リンクを作れないため飛ばす: " + e);
            }
            throw e;
        }

        ClasspathExpander.Result result = ClasspathExpander.expand(List.of(entry(temp.resolve("libs"))));

        assertThat(result.jars()).containsExactly(inside);
        assertThat(result.diagnostics())
                .extracting(Diagnostic::kind)
                .containsExactly(DiagnosticKind.CLASSPATH_ENTRY_SKIPPED);
    }

    @Test
    void argumentIsSplitByTheOsPathSeparatorAndConfigUsesAList() throws IOException {
        Path a = file("a.jar");
        Path b = file("libs/b.jar");
        file("conf/libs/c.jar");
        Path config = temp.resolve("conf/fsa.yaml");
        Files.writeString(config, "projectRoot: p\nentrypoints: e.yaml\nclasspath: [libs, ../a.jar]\n");

        EffectiveSettings fromArgument = SettingsResolver.resolve(
                        Command.ANALYZE,
                        Map.of(
                                "projectRoot", "p",
                                "entrypoints", "e.yaml",
                                "classpath", List.of("a.jar" + File.pathSeparator + "libs")),
                        temp)
                .settings();
        EffectiveSettings fromConfig = SettingsResolver.resolve(
                        Command.ANALYZE, Map.of("config", config.toString()), temp)
                .settings();

        assertThat(fromArgument.classpath()).containsExactly(a, b);
        assertThat(fromConfig.classpath()).containsExactly(temp.resolve("conf/libs/c.jar"), a);
    }

    @Test
    void theOtherSeparatorIsNotASeparator() throws IOException {
        file("a.jar");
        file("b.jar");
        String other = File.pathSeparator.equals(";") ? ":" : ";";

        try {
            SettingsResolver.resolve(
                    Command.ANALYZE,
                    Map.of(
                            "projectRoot",
                            "p",
                            "entrypoints",
                            "e.yaml",
                            "classpath",
                            List.of("a.jar" + other + "b.jar")),
                    temp);
            throw new AssertionError("expected FsaInputException");
        } catch (FsaInputException e) {
            assertThat(e.item()).isEqualTo("--classpath");
        }
    }
}
