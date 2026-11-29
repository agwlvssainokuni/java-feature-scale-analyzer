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
import static org.assertj.core.api.Assertions.tuple;

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** ひな形の YAML（BR3.1・BR3.3、NFR11.1）のテスト。出力は u4 の DefinitionLoader で読み戻して確かめる。 */
class TemplateWriterTest {

    @TempDir
    Path temp;

    private static EntrypointCandidate candidate(String type, String name, String id, String description) {
        return new EntrypointCandidate(
                new MethodSignature(type, name, List.of("java.lang.String[]")),
                TriggerKind.REQUEST_MAPPING,
                AnnotationCatalog.GET_MAPPING,
                id,
                description,
                "a/A.java",
                1);
    }

    private List<FeatureDefinition> readBack(byte[] yaml) throws IOException {
        Path file = temp.resolve("entrypoints.yaml");
        Files.deleteIfExists(file);
        Files.write(file, yaml);
        return DefinitionLoader.create().loadEntrypoints(file);
    }

    @Test
    void valuesWithYamlSymbolsAndControlCharactersReadBackAsTheSameStrings() throws IOException {
        List<String> raw = List.of(
                "GET /a: b # c & d * e ! f",
                "yes",
                "null",
                "~",
                "'quoted' \"double\" \\back",
                "- [x] {y}",
                "line1\nline2\r\nline3",
                "tab\there\u001b[31m end",
                "GET /" + "x".repeat(160),
                "@EventListener",
                "日本語の説明 %s".formatted("|>"));
        List<EntrypointCandidate> candidates = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            candidates.add(candidate("a.C" + (char) ('A' + i), "m", "ID_" + i, DisplayText.quote(raw.get(i))));
        }

        byte[] yaml = new TemplateWriter("0.1.0-SNAPSHOT").write(candidates);
        List<FeatureDefinition> features = readBack(yaml);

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
    void rawLineBreaksInValuesStillReadBackAsOneString() throws IOException {
        // DisplayText を通さない値でも、Jackson が引用して1つの文字列として書く（別の項目を作らない）
        String description = "a\nfeatureId: EVIL\n- method: x.Y#z()";
        byte[] yaml = new TemplateWriter("1.0").write(List.of(candidate("a.C", "m", "SAFE", description)));

        List<FeatureDefinition> features = readBack(yaml);

        assertThat(features).singleElement().satisfies(f -> {
            assertThat(f.featureId()).isEqualTo("SAFE");
            assertThat(f.description()).isEqualTo(description);
        });
    }

    @Test
    void outputHasNoDocumentMarkerCarriageReturnOrFoldedLines() {
        String longValue = "GET /" + "segment-".repeat(40);
        byte[] yaml = new TemplateWriter("0.1.0").write(List.of(candidate("a.C", "m", "LONG", longValue)));
        String text = new String(yaml, StandardCharsets.UTF_8);

        assertThat(text).doesNotContain("---").doesNotContain("\r").endsWith("\n");
        assertThat(text.lines().filter(line -> line.contains("segment-")))
                .singleElement()
                .satisfies(line -> assertThat(line).contains(longValue).doesNotEndWith("\\"));
        assertThat(text).startsWith("# fsa 0.1.0 が出力したエントリポイント定義のひな形です。\n" + TemplateWriter.NOTE_LINE + "\n");
        assertThat(text).contains("description: \"" + longValue + "\"");
    }

    @Test
    void sameInputGivesTheSameBytesWhateverTheOrder() {
        EntrypointCandidate a = candidate("a.A", "m", "A_M", "GET /a");
        EntrypointCandidate b = candidate("a.B", "m", "B_M", "GET /b");
        TemplateWriter writer = new TemplateWriter("0.1.0");

        assertThat(writer.write(List.of(b, a))).isEqualTo(writer.write(List.of(a, b)));
        assertThat(new String(writer.write(List.of(b, a)), StandardCharsets.UTF_8).indexOf("A_M"))
                .isLessThan(new String(writer.write(List.of(b, a)), StandardCharsets.UTF_8).indexOf("B_M"));
    }

    @Test
    void noCandidatesGiveAnEmptyTemplate() {
        String text = new String(new TemplateWriter("0.1.0").write(List.of()), StandardCharsets.UTF_8);

        assertThat(text)
                .isEqualTo("# fsa 0.1.0 が出力したエントリポイント定義のひな形です。\n"
                        + TemplateWriter.NOTE_LINE
                        + "\n"
                        + TemplateWriter.EMPTY_LINE
                        + "\n"
                        + "schemaVersion: \"1.0\"\n"
                        + "features: []\n");
    }

    @Test
    void versionsWithOtherCharactersAreNotWritten() {
        String text = new String(new TemplateWriter("1.0\n# injected").write(List.of()), StandardCharsets.UTF_8);

        assertThat(text).startsWith("# fsa が出力したエントリポイント定義のひな形です。\n").doesNotContain("injected");
        assertThat(new String(new TemplateWriter(null).write(List.of()), StandardCharsets.UTF_8))
                .startsWith("# fsa が出力した");
    }
}
