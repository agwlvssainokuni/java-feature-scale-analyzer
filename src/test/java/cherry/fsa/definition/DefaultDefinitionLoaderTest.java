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
package cherry.fsa.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** エントリポイント定義の読み込みのテスト（FR1.2・FR1.6・FR1.7、BR3.1〜BR3.5、BR6.1。u1 の YamlDefinitionLoaderTest を引き継ぐ）。 */
class DefaultDefinitionLoaderTest {

    private final DefinitionLoader loader = DefinitionLoader.create();

    @TempDir
    Path temp;

    private static Path fixture(String name) throws URISyntaxException {
        return Path.of(DefaultDefinitionLoaderTest.class
                .getResource("/fixtures/inputs/definitions/" + name)
                .toURI());
    }

    private Path write(String name, String content) throws IOException {
        Path file = temp.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    private FsaInputException loadError(String content) throws IOException {
        return loadError("entrypoints.yaml", content);
    }

    private FsaInputException loadError(String name, String content) throws IOException {
        Path file = write(name, content);
        try {
            loader.loadEntrypoints(file);
        } catch (FsaInputException e) {
            return e;
        }
        throw new AssertionError("expected FsaInputException");
    }

    @Test
    void yamlAndJsonGiveTheSameFeatures() throws URISyntaxException {
        List<FeatureDefinition> yaml = loader.loadEntrypoints(fixture("entrypoints.yaml"));
        List<FeatureDefinition> json = loader.loadEntrypoints(fixture("entrypoints.json"));

        assertThat(json).isEqualTo(yaml);
        assertThat(yaml).extracting(FeatureDefinition::featureId).containsExactly("ORDER_PLACE", "ORDER_CANCEL");
        assertThat(yaml.getFirst().description()).isEqualTo("受注登録");
        assertThat(yaml.get(1).entrypoints().get(1))
                .isEqualTo(new MethodSelector(
                        "cherry.app.order.OrderController$Inner", "<init>", List.of("java.lang.String[]", "long")));
    }

    @Test
    void oneEntrypointForTwoFeaturesAndTwoEntrypointsForOneFeature() throws URISyntaxException {
        List<FeatureDefinition> features = loader.loadEntrypoints(fixture("entrypoints.yaml"));

        assertThat(features.get(0).entrypoints()).hasSize(2);
        assertThat(features.get(1).entrypoints())
                .contains(features.get(0).entrypoints().getFirst());
    }

    @Test
    void omittedArgumentsSelectAllOverloads() throws IOException {
        Path file = write("e.yaml", """
                features:
                  - featureId: ALL
                    entrypoints:
                      - method: cherry.Sample#save
                  - featureId: ONE
                    entrypoints:
                      - method: cherry.Sample#save(java.lang.String)
                """);
        MethodSignature one = new MethodSignature("cherry.Sample", "save", List.of("java.lang.String"));
        MethodSignature two = new MethodSignature("cherry.Sample", "save", List.of("java.lang.String", "int"));

        List<FeatureDefinition> features = loader.loadEntrypoints(file);

        MethodSelector all = features.get(0).entrypoints().getFirst();
        MethodSelector single = features.get(1).entrypoints().getFirst();
        assertThat(List.of(one, two)).allMatch(all::matches);
        assertThat(List.of(one, two)).filteredOn(single::matches).containsExactly(one);
    }

    @Test
    void missingFeatureIdShowsFileLineItemAndFix() throws IOException {
        FsaInputException e = loadError("""
                features:
                  - featureId: F1
                    entrypoints:
                      - method: a.C#m()
                  - entrypoints:
                      - method: a.C#n()
                """);

        assertThat(e.problems()).singleElement().satisfies(p -> {
            assertThat(p.file()).isEqualTo(temp.resolve("entrypoints.yaml"));
            assertThat(p.line()).isEqualTo(5);
            assertThat(p.item()).isEqualTo("features[1].featureId");
            assertThat(p.reason()).contains("featureId がありません");
            assertThat(p.fix()).contains("1〜64文字");
        });
    }

    @Test
    void duplicatesAndUnknownItemsAreCollectedInLineOrder() throws IOException {
        FsaInputException e = loadError("""
                schemaVersion: "2.0"
                features:
                  - featureId: F1
                    descripton: typo
                    entrypoints:
                      - method: a.C#m()
                      - method: a.C#m()
                  - featureId: F1
                    entrypoints: [{method: "a.C#n()", extra: 1}]
                unknownRoot: x
                """);

        assertThat(e.problems())
                .extracting(InputProblem::line, InputProblem::item)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(1, "schemaVersion"),
                        org.assertj.core.groups.Tuple.tuple(4, "features[0].descripton"),
                        org.assertj.core.groups.Tuple.tuple(7, "features[0].entrypoints[1].method"),
                        org.assertj.core.groups.Tuple.tuple(8, "features[1].featureId"),
                        org.assertj.core.groups.Tuple.tuple(9, "features[1].entrypoints[0].extra"),
                        org.assertj.core.groups.Tuple.tuple(10, "unknownRoot"));
        assertThat(e.problems().get(1).reason()).contains("知らない項目「descripton」");
        assertThat(e.problems().get(1).fix()).contains("featureId・description・entrypoints");
        assertThat(e.problems().get(2).reason()).contains("同じ起点");
        assertThat(e.problems().get(3).reason()).contains("重複");
    }

    @Test
    void moreThanTwentyProblemsShowTwentyAndTheRestCount() throws IOException {
        StringBuilder text = new StringBuilder("features:\n");
        for (int i = 0; i < 23; i++) {
            text.append("  - entrypoints: [{method: \"a.C#m()\"}]\n");
        }

        FsaInputException e = loadError(text.toString());

        assertThat(e.problems()).hasSize(20);
        assertThat(e.omittedCount()).isEqualTo(3);
        assertThat(e.problems()).extracting(InputProblem::line).isSorted();
    }

    @Test
    void wrongExtensionIsError() throws IOException {
        FsaInputException e = loadError("entrypoints.txt", "features: []\n");

        assertThat(e.item()).isEqualTo("--entrypoints");
        assertThat(e.fix()).contains(".yaml", ".json");
        assertThat(loadError("entrypoints.csv", "a,b\n").reason()).contains("拡張子");
    }

    @Test
    void nonCanonicalSignaturesShowHowToWriteThem() throws IOException {
        FsaInputException e = loadError("""
                features:
                  - featureId: F1
                    entrypoints:
                      - method: a.C#m(java.util.List<java.lang.String>)
                      - method: a.C#m(java.lang.String...)
                      - method: a.C#m(String)
                      - method: a.C#m(int, long)
                      - method: C#m()
                      - method: a.C#m((
                      - method: a.C#<init>(int[])
                """);

        assertThat(e.problems())
                .extracting(InputProblem::fix)
                .satisfiesExactly(
                        fix -> assertThat(fix).contains("java.util.List"),
                        fix -> assertThat(fix).contains("java.lang.String[]"),
                        fix -> assertThat(fix).contains("java.lang.String"),
                        fix -> assertThat(fix).contains("空白を入れずに"),
                        fix -> assertThat(fix).contains("FQCN"),
                        fix -> assertThat(fix).contains("型の FQCN#メソッド名"));
    }

    @Test
    void yamlWithTagsAliasesOrSyntaxErrorsIsRejected() throws IOException {
        assertThat(loadError("""
                        features:
                          - featureId: !!str F1
                            entrypoints:
                              - method: a.C#m()
                        """).reason()).contains("型の指定");
        assertThat(loadError("features: !!javax.script.ScriptEngineManager [x]\n")
                        .reason())
                .contains("型の指定");
        assertThat(loadError("features: [unclosed\n").reason()).contains("YAML");
        assertThat(loadError("entrypoints.json", "{\"features\": [}").reason()).contains("JSON");
    }

    @Test
    void emptyOrMissingFeaturesIsError() throws IOException {
        assertThat(loadError("""
                        features:
                          - featureId: F1
                            entrypoints: []
                        """).item()).isEqualTo("features[0].entrypoints");
        assertThat(loadError("features: []\n").item()).isEqualTo("features");
        assertThat(loadError("").item()).isEqualTo("features");
        assertThat(loadError("schemaVersion: \"1.0\"\n").reason()).contains("features がありません");
        assertThat(loadError("- a\n").reason()).contains("対応表");
        assertThat(loadError("features: x\n").reason()).contains("並び");
        assertThat(loadError("features:\n  - featureId: 12\n    entrypoints: [{method: a.C#m}]\n")
                        .reason())
                .contains("文字列");
        assertThat(loadError("features:\n  - featureId: \"受注 登録\"\n    entrypoints: [{method: a.C#m}]\n")
                        .reason())
                .contains("形が正しくありません");
        assertThat(loadError("features:\n  - featureId: F\n    entrypoints: [{}]\n")
                        .reason())
                .contains("method がありません");
    }

    @Test
    void missingFileIsError() {
        assertThatThrownBy(() -> loader.loadEntrypoints(temp.resolve("none.yaml")))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.item()).isEqualTo("--entrypoints"));
    }

    @Test
    void schemaVersionOneDotXIsAccepted() throws IOException {
        Path file = write("e.yaml", """
                schemaVersion: 1.2
                features:
                  - featureId: F1
                    description:
                    entrypoints: [{method: a.C#m}]
                """);

        assertThat(loader.loadEntrypoints(file))
                .singleElement()
                .satisfies(f -> assertThat(f.description()).isEmpty());
    }
}
