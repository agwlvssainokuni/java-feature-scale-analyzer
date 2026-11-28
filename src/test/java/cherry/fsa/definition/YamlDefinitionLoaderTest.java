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
import cherry.fsa.core.MethodSelector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class YamlDefinitionLoaderTest {

    private final DefinitionLoader loader = new YamlDefinitionLoader();

    @TempDir
    Path temp;

    private Path yaml(String content) throws IOException {
        Path file = temp.resolve("entrypoints.yaml");
        Files.writeString(file, content);
        return file;
    }

    private FsaInputException loadError(String content) throws IOException {
        Path file = yaml(content);
        try {
            loader.loadEntrypoints(file);
        } catch (FsaInputException e) {
            return e;
        }
        throw new AssertionError("expected FsaInputException");
    }

    @Test
    void readsValidDefinition() throws IOException {
        Path file = yaml("""
                schemaVersion: "1.0"
                features:
                  - featureId: ORDER_PLACE
                    description: 受注登録
                    entrypoints:
                      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)
                  - featureId: ORDER_CANCEL
                    entrypoints:
                      - method: cherry.app.order.OrderController#cancel
                """);

        List<FeatureDefinition> features = loader.loadEntrypoints(file);

        assertThat(features).extracting(FeatureDefinition::featureId).containsExactly("ORDER_PLACE", "ORDER_CANCEL");
        assertThat(features.getFirst().description()).isEqualTo("受注登録");
        assertThat(features.getFirst().entrypoints())
                .containsExactly(new MethodSelector(
                        "cherry.app.order.OrderController", "place", List.of("cherry.app.order.OrderForm")));
    }

    @Test
    void omittedArgumentsBecomeAllOverloadsSelector() throws IOException {
        Path file = yaml("""
                features:
                  - featureId: BATCH
                    entrypoints:
                      - method: a.Batch#run
                      - method: a.Batch#stop()
                """);

        List<MethodSelector> selectors = loader.loadEntrypoints(file).getFirst().entrypoints();

        assertThat(selectors.get(0).isAllOverloads()).isTrue();
        assertThat(selectors.get(1).isAllOverloads()).isFalse();
        assertThat(selectors.get(1).parameterTypes()).isEmpty();
    }

    @Test
    void oneEntrypointForTwoFeaturesAndTwoEntrypointsForOneFeature() throws IOException {
        Path file = yaml("""
                features:
                  - featureId: F1
                    entrypoints:
                      - method: a.C#m()
                      - method: a.C#n()
                  - featureId: F2
                    entrypoints:
                      - method: a.C#m()
                """);

        List<FeatureDefinition> features = loader.loadEntrypoints(file);

        assertThat(features.get(0).entrypoints()).hasSize(2);
        assertThat(features.get(1).entrypoints())
                .containsExactly(features.get(0).entrypoints().getFirst());
    }

    @Test
    void missingFeatureIdNamesItemReasonAndFix() throws IOException {
        FsaInputException e = loadError("""
                features:
                  - entrypoints:
                      - method: a.C#m()
                """);

        assertThat(e.item()).isEqualTo("features[0].featureId");
        assertThat(e.reason()).contains("featureId がありません");
        assertThat(e.fix()).contains("1〜64文字");
        assertThat(e.file()).isEqualTo(temp.resolve("entrypoints.yaml"));
    }

    @Test
    void duplicateFeatureIdIsError() throws IOException {
        FsaInputException e = loadError("""
                features:
                  - featureId: F1
                    entrypoints: [{method: "a.C#m()"}]
                  - featureId: F1
                    entrypoints: [{method: "a.C#n()"}]
                """);

        assertThat(e.item()).isEqualTo("features[1].featureId");
        assertThat(e.reason()).contains("重複");
    }

    @Test
    void malformedFeatureIdOrMethodIsError() throws IOException {
        assertThat(loadError("""
                        features:
                          - featureId: "受注 登録"
                            entrypoints: [{method: "a.C#m()"}]
                        """).reason()).contains("形が正しくありません");
        assertThat(loadError("""
                        features:
                          - featureId: F1
                            entrypoints: [{method: "a.C#m(int, long)"}]
                        """).item()).isEqualTo("features[0].entrypoints[0].method");
    }

    @Test
    void emptyEntrypointsOrFeaturesIsError() throws IOException {
        assertThat(loadError("""
                        features:
                          - featureId: F1
                            entrypoints: []
                        """).item()).isEqualTo("features[0].entrypoints");
        assertThat(loadError("features: []\n").item()).isEqualTo("features");
        assertThat(loadError("").item()).isEqualTo("features");
    }

    @Test
    void yamlWithTagsIsRejected() throws IOException {
        FsaInputException e = loadError("""
                features:
                  - featureId: !!str F1
                    entrypoints:
                      - method: a.C#m()
                """);

        assertThat(e.reason()).contains("型の指定");
        assertThat(loadError("features: !!javax.script.ScriptEngineManager [x]\n")
                        .reason())
                .contains("型の指定");
    }

    @Test
    void missingOrBrokenFileIsError() throws IOException {
        assertThatThrownBy(() -> loader.loadEntrypoints(temp.resolve("none.yaml")))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.item()).isEqualTo("--entrypoints"));
        assertThat(loadError("features: [unclosed\n").reason()).contains("YAML");
    }
}
