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

import cherry.fsa.core.InputProblem;
import cherry.fsa.definition.DocumentNode.ArrayNode;
import cherry.fsa.definition.DocumentNode.ObjectNode;
import cherry.fsa.definition.DocumentNode.ScalarNode;
import cherry.fsa.definition.DocumentNode.ScalarType;
import cherry.fsa.definition.SafeDocuments.Format;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 位置つきの安全な読み込みのテスト（NFR10.1〜NFR10.3、BR3.5、security-design.md 2）。壊れた例はテストの中で文字列から作る。 */
class SafeDocumentsTest {

    @TempDir
    Path temp;

    private Path write(String name, String content) throws IOException {
        Path file = temp.resolve(name);
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }

    private SafeDocuments.Document yaml(String content) throws IOException {
        return SafeDocuments.readTree(write("d.yaml", content), "--entrypoints", Format.YAML);
    }

    private SafeDocuments.Document json(String content) throws IOException {
        return SafeDocuments.readTree(write("d.json", content), "--entrypoints", Format.JSON);
    }

    private static List<String> reasons(SafeDocuments.Document document) {
        return document.problems().stream().map(InputProblem::reason).toList();
    }

    @Test
    void buildsTreeWithPositions() throws IOException {
        SafeDocuments.Document document = yaml("""
                schemaVersion: "1.0"
                features:
                  - featureId: F1
                    count: 3
                    on: true
                    empty:
                    nothing: null
                """);

        assertThat(document.problems()).isEmpty();
        ObjectNode root = (ObjectNode) document.root();
        assertThat(root.fields()).extracting(DocumentNode.Field::name).containsExactly("schemaVersion", "features");
        ArrayNode features = (ArrayNode) root.field("features").orElseThrow().value();
        ObjectNode first = (ObjectNode) features.items().getFirst();
        assertThat(first.line()).isEqualTo(3);
        DocumentNode.Field featureId = first.field("featureId").orElseThrow();
        assertThat(featureId.line()).isEqualTo(3);
        assertThat(featureId.value()).isEqualTo(new ScalarNode(3, 16, ScalarType.STRING, "F1"));
        assertThat(((ScalarNode) first.field("count").orElseThrow().value()).type())
                .isEqualTo(ScalarType.NUMBER);
        assertThat(((ScalarNode) first.field("on").orElseThrow().value()).type())
                .isEqualTo(ScalarType.BOOLEAN);
        // Jackson 3 の YAML は、空の値を空の文字列として読む
        assertThat(first.field("empty").orElseThrow().value()).isEqualTo(new ScalarNode(6, 11, ScalarType.STRING, ""));
        assertThat(((ScalarNode) first.field("nothing").orElseThrow().value()).type())
                .isEqualTo(ScalarType.NULL);
        assertThat(first.field("count").orElseThrow().line()).isEqualTo(4);
    }

    @Test
    void rejectsTagsAnywhere() throws IOException {
        SafeDocuments.Document document = yaml("""
                a: !!str x
                !!str b: y
                c: !!javax.script.ScriptEngineManager [x]
                d: ! z
                """);

        assertThat(document.problems()).extracting(InputProblem::line).containsExactly(1, 2, 3, 4);
        assertThat(reasons(document)).allSatisfy(r -> assertThat(r).contains("型の指定"));
    }

    @Test
    void rejectsAnchorsAliasesAndMergeKeys() throws IOException {
        SafeDocuments.Document document = yaml("""
                base: &b
                  x: 1
                scalar: &s 2
                copy: *b
                merged:
                  <<: *b
                  y: 3
                """);

        assertThat(document.problems())
                .extracting(p -> p.line() + ":" + p.reason().substring(0, 2))
                .containsExactly("1:アン", "3:アン", "4:別名", "6:別名", "6:マー");
    }

    @Test
    void billionLaughsDoesNotExpand() throws IOException {
        StringBuilder text =
                new StringBuilder("a: &a [\"lol\",\"lol\",\"lol\",\"lol\",\"lol\",\"lol\",\"lol\",\"lol\",\"lol\"]\n");
        for (char c = 'b'; c <= 'j'; c++) {
            char prev = (char) (c - 1);
            text.append(c).append(": &").append(c).append(" [");
            for (int i = 0; i < 9; i++) {
                text.append(i == 0 ? "" : ",").append('*').append(prev);
            }
            text.append("]\n");
        }

        SafeDocuments.Document document = yaml(text.toString());

        assertThat(reasons(document)).anySatisfy(r -> assertThat(r).startsWith("別名"));
        assertThat(document.problems().size()).isLessThan(200);
    }

    @Test
    void rejectsDuplicateKeysAndKeepsTheFirst() throws IOException {
        SafeDocuments.Document document = yaml("""
                features:
                  - featureId: F1
                    featureId: F2
                """);

        assertThat(document.problems()).singleElement().satisfies(p -> {
            assertThat(p.line()).isEqualTo(3);
            assertThat(p.item()).isEqualTo("features[0].featureId");
            assertThat(p.reason()).contains("重複");
        });
        ObjectNode feature = (ObjectNode) ((ArrayNode) ((ObjectNode) document.root())
                        .field("features")
                        .orElseThrow()
                        .value())
                .items()
                .getFirst();
        assertThat(((ScalarNode) feature.field("featureId").orElseThrow().value()).text())
                .isEqualTo("F1");
    }

    @Test
    void rejectsSecondDocumentOnce() throws IOException {
        assertThat(yaml("a: 1\n---\nb: 2\n---\nc: 3\n").problems())
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.reason()).contains("2つめの文書");
                    assertThat(p.line()).isEqualTo(2);
                });
        assertThat(reasons(yaml("a: 1\n---\n"))).singleElement().asString().contains("2つめの文書");
        assertThat(reasons(json("{\"a\": 1} {\"b\": 2}")))
                .singleElement()
                .asString()
                .contains("2つめの文書");
    }

    @Test
    void depthSixtyFourIsReadAndSixtyFiveIsRejected() throws IOException {
        assertThat(yaml("[".repeat(64) + "]".repeat(64) + "\n").problems()).isEmpty();
        assertThat(json("[".repeat(64) + "]".repeat(64)).problems()).isEmpty();

        SafeDocuments.Document deepYaml = yaml("[".repeat(65) + "]".repeat(65) + "\n");
        SafeDocuments.Document deepJson = json("[".repeat(65) + "]".repeat(65));

        assertThat(reasons(deepYaml)).singleElement().asString().contains("入れ子が深すぎる");
        assertThat(deepYaml.root()).isNull();
        assertThat(reasons(deepJson)).singleElement().asString().contains("入れ子が深すぎる");
    }

    @Test
    void readsYamlLargerThanThreeMegabytes() throws IOException {
        // snakeyaml-engine の既定の上限（3,145,728 文字）を超えても、10 MB までは読める
        StringBuilder text = new StringBuilder("items:\n");
        String line = "  - " + "x".repeat(95) + "\n";
        while (text.length() < 4 * 1024 * 1024) {
            text.append(line);
        }

        SafeDocuments.Document document = yaml(text.toString());

        assertThat(document.problems()).isEmpty();
        assertThat(((ArrayNode) ((ObjectNode) document.root())
                                .field("items")
                                .orElseThrow()
                                .value())
                        .items())
                .hasSizeGreaterThan(40_000);
    }

    @Test
    void stopsAtSyntaxErrorKeepingEarlierProblems() throws IOException {
        SafeDocuments.Document document = yaml("""
                a: !!str x
                b: [unclosed
                c: 1
                """);

        assertThat(document.problems()).hasSize(2);
        assertThat(document.problems().get(0).reason()).contains("型の指定");
        assertThat(document.problems().get(1).reason()).startsWith("YAML として読めません");
        assertThat(document.problems().get(1).line()).isGreaterThanOrEqualTo(2);
        assertThat(document.root()).isNull();
    }

    @Test
    void jsonGetsTheSameTreeChecks() throws IOException {
        SafeDocuments.Document document = json("""
                {
                  "features": [
                    {"featureId": "F1", "featureId": "F2", "<<": {}}
                  ],
                  "n": 1.5,
                  "z": null
                }
                """);

        assertThat(document.problems())
                .extracting(InputProblem::line, InputProblem::reason)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(3, "キー「featureId」が重複しています。"),
                        org.assertj.core.groups.Tuple.tuple(3, "マージキー（<<）は使えません。"));
        ObjectNode root = (ObjectNode) document.root();
        assertThat(root.field("n").orElseThrow().value()).isEqualTo(new ScalarNode(5, 8, ScalarType.NUMBER, "1.5"));
        assertThat(((ScalarNode) root.field("z").orElseThrow().value()).type()).isEqualTo(ScalarType.NULL);

        SafeDocuments.Document broken = json("{\n  \"a\": [1,\n}\n");
        assertThat(broken.problems()).singleElement().satisfies(p -> {
            assertThat(p.reason()).startsWith("JSON として読めません");
            assertThat(p.line()).isEqualTo(3);
        });
    }

    @Test
    void emptyDocumentHasNoRoot() throws IOException {
        assertThat(yaml("").root()).isNull();
        assertThat(yaml("# only a comment\n").problems()).isEmpty();
        assertThat(json("").root()).isNull();
    }

    @Test
    void csvHandlesQuotesNewlinesInValuesAndLineNumbers() throws IOException {
        Path file = write("p.csv", """
                id,granularity,matchBy,pattern
                common-util,FILE,GLOB,**/common/**/*.java
                ,METHOD,SIGNATURE,"cherry.app.order.OrderService#audit(java.lang.String,int)"
                "multi
                line",CLASS,SUFFIX,"say ""hi""\"

                last,CLASS,PACKAGE,cherry.app
                """);

        SafeDocuments.CsvDocument csv = SafeDocuments.readCsv(file, "--platform");

        assertThat(csv.problems()).isEmpty();
        assertThat(csv.rows()).extracting(SafeDocuments.CsvRow::line).containsExactly(1, 2, 3, 4, 6, 7);
        assertThat(csv.rows().get(0).cells()).containsExactly("id", "granularity", "matchBy", "pattern");
        assertThat(csv.rows().get(2).cells())
                .containsExactly(
                        "", "METHOD", "SIGNATURE", "cherry.app.order.OrderService#audit(java.lang.String,int)");
        assertThat(csv.rows().get(3).cells()).containsExactly("multi\nline", "CLASS", "SUFFIX", "say \"hi\"");
        assertThat(csv.rows().get(5).cells()).containsExactly("last", "CLASS", "PACKAGE", "cherry.app");
    }

    @Test
    void csvReportsUnclosedQuote() throws IOException {
        Path file = write("p.csv", "id,granularity,matchBy,pattern\n,FILE,GLOB,\"**/a\n");

        SafeDocuments.CsvDocument csv = SafeDocuments.readCsv(file, "--platform");

        assertThat(csv.problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).startsWith("CSV として読めません"));
    }

    @Test
    void formatIsDecidedByExtension() {
        assertThat(Format.of(Path.of("a.yaml"))).contains(Format.YAML);
        assertThat(Format.of(Path.of("a.YML"))).contains(Format.YAML);
        assertThat(Format.of(Path.of("a.json"))).contains(Format.JSON);
        assertThat(Format.of(Path.of("a.csv"))).contains(Format.CSV);
        assertThat(Format.of(Path.of("a.txt"))).isEmpty();
    }
}
