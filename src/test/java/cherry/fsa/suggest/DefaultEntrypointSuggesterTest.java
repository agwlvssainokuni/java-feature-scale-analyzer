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
package cherry.fsa.suggest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import cherry.fsa.core.FsaInputException;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** EntrypointSuggester の組み合わせ（WF2、C6）のテスト。 */
class DefaultEntrypointSuggesterTest {

    @TempDir
    Path temp;

    private final EntrypointSuggester suggester = EntrypointSuggester.create("0.1.0");

    private StructureResult structure() throws IOException {
        return new Sources(temp.resolve("src"))
                .add("a/OrderController.java", """
                        package a;
                        import org.springframework.web.bind.annotation.*;
                        @RestController
                        @RequestMapping("/orders")
                        class OrderController {
                            @GetMapping("/{id}")
                            String show(String id) { return id; }

                            @PostMapping("/a: b # c & d * e ! f\\n- x")
                            void place() {}

                            @PostMapping("/yes")
                            void place(String form) {}
                        }
                        """)
                .add("a/Jobs.java", """
                        package a;
                        import org.springframework.context.event.EventListener;
                        class Jobs {
                            @EventListener
                            void on(Object e) {}
                        }
                        """)
                .analyze();
    }

    @Test
    void candidatesAreSortedBySignatureWithIdsDescriptionsAndLines() throws IOException {
        List<EntrypointCandidate> candidates = suggester.suggest(structure());

        assertThat(candidates)
                .extracting(
                        c -> c.signature().text(),
                        EntrypointCandidate::triggerKind,
                        EntrypointCandidate::suggestedFeatureId,
                        EntrypointCandidate::description,
                        EntrypointCandidate::relativePath,
                        EntrypointCandidate::line)
                .containsExactly(
                        tuple(
                                "a.Jobs#on(java.lang.Object)",
                                TriggerKind.EVENT_LISTENER,
                                "JOBS_ON",
                                "@EventListener",
                                "a/Jobs.java",
                                4),
                        tuple(
                                "a.OrderController#place()",
                                TriggerKind.REQUEST_MAPPING,
                                "ORDER_CONTROLLER_PLACE",
                                "POST /orders/a: b # c & d * e ! f\\u000A- x",
                                "a/OrderController.java",
                                9),
                        tuple(
                                "a.OrderController#place(java.lang.String)",
                                TriggerKind.REQUEST_MAPPING,
                                "ORDER_CONTROLLER_PLACE_2",
                                "POST /orders/yes",
                                "a/OrderController.java",
                                12),
                        tuple(
                                "a.OrderController#show(java.lang.String)",
                                TriggerKind.REQUEST_MAPPING,
                                "ORDER_CONTROLLER_SHOW",
                                "GET /orders/{id}",
                                "a/OrderController.java",
                                6));
    }

    @Test
    void templateReadsBackThroughTheDefinitionLoader() throws IOException {
        List<EntrypointCandidate> candidates = suggester.suggest(structure());
        Path output = temp.resolve("entrypoints.yaml");

        suggester.writeTemplate(candidates, output);

        List<FeatureDefinition> features = DefinitionLoader.create().loadEntrypoints(output);
        assertThat(features)
                .extracting(
                        FeatureDefinition::featureId,
                        FeatureDefinition::description,
                        f -> f.entrypoints().getFirst().text())
                .containsExactlyElementsOf(candidates.stream()
                        .map(c -> tuple(
                                c.suggestedFeatureId(),
                                c.description(),
                                c.signature().text()))
                        .toList());
    }

    @Test
    void sameInputWritesTheSameBytesTwice() throws IOException {
        Path first = temp.resolve("first.yaml");
        Path second = temp.resolve("second.yaml");

        suggester.writeTemplate(suggester.suggest(structure()), first);
        suggester.writeTemplate(suggester.suggest(structure()), second);

        assertThat(Files.readAllBytes(second)).isEqualTo(Files.readAllBytes(first));
    }

    @Test
    void noCandidatesWriteTheEmptyTemplateAndExistingOutputIsRefused() throws IOException {
        StructureResult none =
                new Sources(temp.resolve("none")).add("n/Plain.java", """
                        package n;
                        class Plain { void m() {} }
                        """).analyze();
        Path output = temp.resolve("empty.yaml");

        List<EntrypointCandidate> candidates = suggester.suggest(none);
        suggester.writeTemplate(candidates, output);

        assertThat(candidates).isEmpty();
        assertThat(Files.readString(output, StandardCharsets.UTF_8))
                .contains(TemplateWriter.EMPTY_LINE)
                .endsWith("features: []\n");
        assertThatThrownBy(() -> suggester.writeTemplate(candidates, output)).isInstanceOf(FsaInputException.class);
    }
}
