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
import static org.assertj.core.groups.Tuple.tuple;

import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.EffectiveSettings.Command;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 設定を決める部品のテスト（FR1.4、BR5.1〜BR5.4。設定ファイルの読み込み ConfigFileReader を含む）。 */
class SettingsResolverTest {

    @TempDir
    Path temp;

    private Path write(String relative, String content) throws IOException {
        Path file = temp.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        return file;
    }

    private static Map<String, Object> args(Object... keyValues) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private EffectiveSettings resolve(Map<String, Object> arguments) {
        return SettingsResolver.resolve(Command.ANALYZE, arguments, temp).settings();
    }

    private FsaInputException error(Map<String, Object> arguments) {
        try {
            resolve(arguments);
        } catch (FsaInputException e) {
            return e;
        }
        throw new AssertionError("expected FsaInputException");
    }

    @Test
    void argumentWinsOverConfigAndSourceIsRecorded() throws IOException {
        // FR1.4 の受け入れ基準：設定ファイルで EQUAL_REACH、引数で CALL_COUNT → CALL_COUNT、出どころは argument
        write("conf/fsa.yaml", """
                projectRoot: ../project
                entrypoints: e.yaml
                allocation: EQUAL_REACH
                lang: en
                """);

        EffectiveSettings settings = resolve(args("config", "conf/fsa.yaml", "allocation", "CALL_COUNT"));

        assertThat(settings.allocationMode()).isEqualTo(AllocationMode.CALL_COUNT);
        assertThat(settings.sourceOfEachValue())
                .containsEntry("allocation", ValueSource.ARGUMENT)
                .containsEntry("lang", ValueSource.CONFIG)
                .containsEntry("projectRoot", ValueSource.CONFIG)
                .containsEntry("rulesetVersion", ValueSource.DEFAULT)
                .containsEntry("config", ValueSource.ARGUMENT);
        assertThat(settings.reportLanguage()).isEqualTo("en");
        assertThat(settings.configPath()).isEqualTo(temp.resolve("conf/fsa.yaml"));
    }

    @Test
    void pathsInConfigAreRelativeToTheConfigFileAndArgumentsToTheWorkingDirectory() throws IOException {
        write("conf/fsa.yaml", "projectRoot: ../project\nentrypoints: defs/e.yaml\noutputDir: out\n");

        EffectiveSettings settings = resolve(args("config", "conf/fsa.yaml", "outputDir", "here/out"));

        assertThat(settings.projectRoot()).isEqualTo(temp.resolve("project"));
        assertThat(settings.entrypointsPath()).isEqualTo(temp.resolve("conf/defs/e.yaml"));
        assertThat(settings.outputDir()).isEqualTo(temp.resolve("here/out"));
        assertThat(settings.projectRoot()).isAbsolute();
    }

    @Test
    void listsFromArgumentsReplaceTheConfigListsEntirely() throws IOException {
        write("fsa.yaml", """
                projectRoot: p
                entrypoints: e.yaml
                exclude: ["**/generated/**", "**/gen/**"]
                excludeModules: [web]
                format: [md, csv, md]
                includeTests: true
                """);

        EffectiveSettings settings =
                resolve(args("config", "fsa.yaml", "exclude", List.of("**/tmp/**"), "format", "json,md"));

        assertThat(settings.exclude()).containsExactly("**/tmp/**");
        assertThat(settings.excludeModules()).containsExactly("web");
        assertThat(settings.formats()).containsExactly("json", "md");
        assertThat(settings.includeTests()).isTrue();
        assertThat(settings.sourceOfEachValue())
                .containsEntry("exclude", ValueSource.ARGUMENT)
                .containsEntry("excludeModules", ValueSource.CONFIG)
                .containsEntry("includeTests", ValueSource.CONFIG);
        EffectiveSettings fromConfig = resolve(args("config", "fsa.yaml"));
        assertThat(fromConfig.formats()).containsExactly("md", "csv");
    }

    @Test
    void defaultsWhenNothingIsGiven() {
        EffectiveSettings settings = resolve(args("projectRoot", "p", "entrypoints", "e.yaml"));

        assertThat(settings.outputDir()).isEqualTo(temp.resolve("fsa-out"));
        assertThat(settings.formats()).containsExactly("jsonl", "csv", "md");
        assertThat(settings.allocationMode()).isEqualTo(AllocationMode.EQUAL_REACH);
        assertThat(settings.rulesetVersion()).isEqualTo("1.0");
        assertThat(settings.reportLanguage()).isEqualTo("ja");
        assertThat(settings.includeTests()).isFalse();
        assertThat(settings.platformPath()).isNull();
        assertThat(settings.configPath()).isNull();
        assertThat(settings.sourceOfEachValue()).containsEntry("outputDir", ValueSource.DEFAULT);
    }

    @Test
    void unknownKeysAndWrongTypesInConfigAreCollectedWithLines() throws IOException {
        write("fsa.yaml", """
                projectRoot: p
                entrypoints: e.yaml
                alocation: CALL_COUNT
                includeTests: "yes"
                format: md
                schemaVersion: "2.0"
                """);

        FsaInputException e = error(args("config", "fsa.yaml"));

        assertThat(e.problems())
                .extracting(InputProblem::line, InputProblem::item)
                .containsExactly(
                        tuple(3, "alocation"), tuple(4, "includeTests"), tuple(5, "format"), tuple(6, "schemaVersion"));
        assertThat(e.problems().getFirst().fix()).contains("allocation");
        assertThat(e.problems()).allSatisfy(p -> assertThat(p.file()).isEqualTo(temp.resolve("fsa.yaml")));
    }

    @Test
    void wrongValuesFromArgumentsAndConfigAreCollectedTogether() throws IOException {
        write("fsa.yaml", "projectRoot: p\nentrypoints: e.yaml\nlang: fr\n");

        FsaInputException e = error(args(
                "config", "fsa.yaml",
                "allocation", "RANDOM",
                "format", "md,xml",
                "rulesetVersion", "v 1",
                "exclude", List.of("a/[b]")));

        assertThat(e.problems())
                .extracting(InputProblem::item)
                .containsExactly("--format", "--allocation", "--ruleset-version", "lang", "--exclude");
        assertThat(e.problems().get(1).fix()).contains("EQUAL_REACH", "CALL_COUNT");
        assertThat(e.problems().get(3).line()).isEqualTo(3);
    }

    @Test
    void missingRequiredValuesShowBothArgumentAndConfigForms() {
        FsaInputException e = error(args());

        assertThat(e.problems()).extracting(InputProblem::item).containsExactly("--project-root", "--entrypoints");
        assertThat(e.problems().get(0).fix()).contains("--project-root", "projectRoot:");
        assertThat(e.problems().get(1).reason()).contains("必須の引数がありません：--entrypoints");
        assertThat(SettingsResolver.resolve(Command.REPORT, args(), temp)
                        .settings()
                        .projectRoot())
                .isNull();
    }

    @Test
    void brokenOrMissingConfigFileIsReportedInTheSettingsStage() throws IOException {
        write("tag.yaml", "projectRoot: !!str p\n");

        assertThat(error(args("config", "tag.yaml")).reason()).contains("型の指定");
        assertThat(error(args("config", "none.yaml")).problems())
                .extracting(InputProblem::item)
                .contains("--config");
        write("fsa.txt", "projectRoot: p\n");
        assertThat(error(args("config", "fsa.txt")).reason()).contains("拡張子");
        write("list.yaml", "- a\n");
        assertThat(error(args("config", "list.yaml")).reason()).contains("対応表");
    }

    @Test
    void readsTheSampleConfigFile() throws URISyntaxException {
        Path sample = Path.of(SettingsResolverTest.class
                .getResource("/fixtures/inputs/definitions/fsa-config.yaml")
                .toURI());

        EffectiveSettings settings = resolve(args("config", sample.toString()));

        assertThat(settings.projectRoot())
                .isEqualTo(sample.getParent().resolve("../maven-multi").normalize());
        assertThat(settings.rulesetVersion()).isEqualTo("2.0");
        assertThat(settings.excludeModules()).containsExactly("web");
        assertThat(settings.exclude()).containsExactly("**/generated/**");
    }
}
