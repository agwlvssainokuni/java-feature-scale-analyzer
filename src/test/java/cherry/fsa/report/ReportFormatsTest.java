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
package cherry.fsa.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

/** jsonl・json・csv の出力（BR8.1・BR8.2、FR5.2・FR5.4、NFR10.12、security-design.md 5）。 */
class ReportFormatsTest {

    private static final String RUN_ID = "20261128T100000Z-0000abcd";

    /** 引数にカンマを含むシグネチャ（FR5.4 の受け入れ基準）。 */
    private static final MethodSignature COMMA =
            new MethodSignature("cherry.A", "m", List.of("java.lang.String", "int"));

    private static final MethodSignature OTHER = new MethodSignature("cherry.B", "run", List.of());

    @TempDir
    Path temp;

    private final ReportWriter writer = ReportWriter.create(Messages.create());

    private static String quotePath() {
        return "src/we\"ird,\nname.java";
    }

    private static ReportModel model() {
        AllocationInput input = new AllocationInput(
                RUN_ID,
                AllocationMode.EQUAL_REACH,
                List.of(new FeatureInput("F2", null), new FeatureInput("F1", "説明")),
                List.of(
                        new FileInput(
                                "src/A.java",
                                ParseStatus.PARSED,
                                new LineCounts(10, 1, 1),
                                new LineCounts(0, 1, 1),
                                LineCounts.ZERO),
                        new FileInput(
                                quotePath(),
                                ParseStatus.PARSED,
                                new LineCounts(3, 0, 0),
                                LineCounts.ZERO,
                                LineCounts.ZERO),
                        new FileInput(
                                "=HYPERLINK(1).java",
                                ParseStatus.UNPARSED,
                                new LineCounts(2, 0, 0),
                                new LineCounts(2, 0, 0),
                                LineCounts.ZERO)),
                List.of(
                        new MethodInput(
                                COMMA,
                                "src/A.java",
                                "cherry.A",
                                List.of(),
                                ImplicitRole.NORMAL,
                                new LineCounts(10, 0, 0)),
                        new MethodInput(
                                OTHER,
                                quotePath(),
                                "cherry.B",
                                List.of(),
                                ImplicitRole.NORMAL,
                                new LineCounts(3, 0, 0))),
                List.of(
                        new ReachInput("F1", COMMA, ReachKind.DIRECT, 1),
                        new ReachInput("F2", COMMA, ReachKind.DIRECT, 1),
                        new ReachInput("F2", OTHER, ReachKind.DIRECT, 1),
                        new ReachInput("F1", OTHER, ReachKind.DIRECT, 1)),
                List.of(),
                List.of());
        AllocationResult result = AllocationEngine.create().allocate(input);
        return new ReportModel(
                RUN_ID,
                "1.0",
                "0.1.0",
                Instant.parse("2026-11-28T10:00:00Z"),
                result,
                Map.of(),
                null,
                List.of(),
                Map.of(),
                List.of(),
                List.of(),
                false);
    }

    private static List<Map<String, String>> readCsv(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        List<Map<String, String>> rows = new ArrayList<>();
        try (MappingIterator<Map<String, String>> iterator = new CsvMapper()
                .readerFor(Map.class)
                .with(CsvSchema.emptySchema().withHeader())
                .readValues(text)) {
            while (iterator.hasNext()) {
                rows.add(iterator.next());
            }
        }
        return rows;
    }

    /** 小数は BigDecimal で読む（表示の値を正確に比べるため）。 */
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .build();

    private static List<JsonNode> readJsonl(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8)
                .lines()
                .map(MAPPER::readTree)
                .toList();
    }

    private static String text(JsonNode node) {
        return node.isNull() ? "" : node.asString();
    }

    @Test
    void writesTheSelectedFormatsAndReconciliationLast() throws IOException {
        List<Path> written = writer.write(model(), EnumSet.allOf(Format.class), Language.JA, temp);

        Path result = temp.resolve("result");
        assertThat(written)
                .containsExactly(
                        result.resolve("features.jsonl"),
                        result.resolve("buckets.jsonl"),
                        result.resolve("shares.jsonl"),
                        result.resolve("result.json"),
                        result.resolve("features.csv"),
                        result.resolve("buckets.csv"),
                        result.resolve("shares.csv"),
                        temp.resolve("report.md"),
                        result.resolve("reconciliation.json"));
        for (Path file : written) {
            byte[] bytes = Files.readAllBytes(file);
            assertThat(bytes.length).isPositive();
            assertThat(bytes[0]).as("no BOM in " + file).isNotEqualTo((byte) 0xEF);
        }
        for (Path file : List.of(
                result.resolve("features.csv"),
                result.resolve("features.jsonl"),
                result.resolve("reconciliation.json"))) {
            assertThat(Files.readString(file)).doesNotContain("\r").endsWith("\n");
        }
    }

    @Test
    void reconciliationIsWrittenWhateverTheFormat() {
        List<Path> written = writer.write(model(), Set.of(Format.MD), Language.JA, temp);

        assertThat(written).containsExactly(temp.resolve("report.md"), temp.resolve("result/reconciliation.json"));
    }

    @Test
    void commaQuoteAndNewlineAreQuotedSoColumnsDoNotShift() throws IOException {
        writer.write(model(), Set.of(Format.CSV), Language.JA, temp);

        List<Map<String, String>> shares = readCsv(temp.resolve("result/shares.csv"));
        assertThat(shares).allSatisfy(row -> assertThat(row).hasSize(ReportRows.SHARE_COLUMNS.size()));
        assertThat(shares)
                .filteredOn(row -> row.get("signature").equals("cherry.A#m(java.lang.String,int)"))
                .hasSize(2)
                .allSatisfy(row -> {
                    assertThat(row.get("relativePath")).isEqualTo("src/A.java");
                    assertThat(row.get("code")).isEqualTo("5");
                });
        assertThat(shares).extracting(row -> row.get("relativePath")).contains(quotePath());
        assertThat(Files.readString(temp.resolve("result/shares.csv")))
                .contains("\"cherry.A#m(java.lang.String,int)\"");
        assertThat(Files.readString(temp.resolve("result/features.csv")).lines().findFirst())
                .contains(String.join(",", ReportRows.FEATURE_COLUMNS));
    }

    @Test
    void valuesStartingWithFormulaCharactersGetAQuoteMarkOnlyInCsv() throws IOException {
        ReportModel model = model();
        CsvReportWriter.Written csv = CsvReportWriter.write(model, Files.createDirectories(temp.resolve("result")));

        assertThat(csv.formulaGuarded()).isTrue();
        assertThat(readCsv(temp.resolve("result/shares.csv")))
                .extracting(row -> row.get("relativePath"))
                .contains("'=HYPERLINK(1).java")
                .doesNotContain("=HYPERLINK(1).java");
        // json・jsonl には付けない（値はそのまま）
        JsonlReportWriter.write(model, temp.resolve("result"));
        assertThat(readJsonl(temp.resolve("result/shares.jsonl")))
                .extracting(n -> n.get("relativePath").asString())
                .contains("=HYPERLINK(1).java");
        CsvFormulaGuard guard = new CsvFormulaGuard();
        assertThat(guard.guard("a=b")).isEqualTo("a=b");
        assertThat(guard.guarded()).isFalse();
        assertThat(List.of("+1", "-2", "@x", "\tt", "\rr").stream().map(guard::guard))
                .containsExactly("'+1", "'-2", "'@x", "'\tt", "'\rr");
        assertThat(guard.guard(null)).isNull();
    }

    @Test
    void everyFormatCarriesTheSameValues() throws IOException {
        writer.write(model(), EnumSet.allOf(Format.class), Language.JA, temp);
        Path result = temp.resolve("result");

        List<JsonNode> jsonl = readJsonl(result.resolve("features.jsonl"));
        List<Map<String, String>> csv = readCsv(result.resolve("features.csv"));
        JsonNode json = MAPPER.readTree(Files.readString(result.resolve("result.json")));

        assertThat(jsonl).extracting(n -> n.get("featureId").asString()).containsExactly("F1", "F2");
        assertThat(csv).extracting(r -> r.get("featureId")).containsExactly("F1", "F2");
        for (int i = 0; i < 2; i++) {
            for (String column : ReportRows.FEATURE_COLUMNS) {
                JsonNode fromJsonl = jsonl.get(i).get(column);
                JsonNode fromJson = json.get("features").get(i).get(column);
                if (column.endsWith("Display")) {
                    assertThat(new BigDecimal(csv.get(i).get(column)))
                            .as(column)
                            .isEqualByComparingTo(fromJsonl.decimalValue());
                    assertThat(fromJson.decimalValue()).as(column).isEqualByComparingTo(fromJsonl.decimalValue());
                } else {
                    assertThat(csv.get(i).get(column)).as(column).isEqualTo(fromJsonl.asString());
                    assertThat(fromJson.asString()).as(column).isEqualTo(fromJsonl.asString());
                }
            }
        }
        // F1 と F2 は 10 行のメソッドと 3 行のメソッドを半分ずつ、メソッド外の comment・blank も半分ずつ
        assertThat(jsonl.getFirst().get("code").asString()).isEqualTo("13/2");
        assertThat(jsonl.getFirst().get("codeDisplay").decimalValue()).isEqualByComparingTo("6.50");
        assertThat(jsonl.getFirst().get("allocatedComment").asString()).isEqualTo("1/2");
        assertThat(csv.getFirst()).doesNotContainKey("allocatedComment");
        List<JsonNode> buckets = readJsonl(result.resolve("buckets.jsonl"));
        assertThat(buckets)
                .extracting(n -> n.get("bucket").asString())
                .containsExactly("PLATFORM", "UNREACHED", "UNATTRIBUTED", "UNPARSED");
        assertThat(readCsv(result.resolve("buckets.csv")).get(3).get("code")).isEqualTo("2");
        assertThat(json.get("shares").size())
                .isEqualTo(readJsonl(result.resolve("shares.jsonl")).size());
    }

    @Test
    void reconciliationHoldsTargetsDiffAndRoundingNotes() throws IOException {
        writer.write(model(), Set.of(Format.JSONL), Language.JA, temp);

        JsonNode node = MAPPER.readTree(Files.readString(temp.resolve("result/reconciliation.json")));

        assertThat(node.get("runId").asString()).isEqualTo(RUN_ID);
        assertThat(node.get("status").asString()).isEqualTo("OK");
        assertThat(node.get("grandTotals").get("code").asInt()).isEqualTo(15);
        assertThat(node.get("diff").get("code").asString()).isEqualTo("0");
        assertThat(node.get("sumOfTargets").size()).isEqualTo(6);
        assertThat(node.get("sumOfTargets").get(0).get("featureId").asString()).isEqualTo("F1");
        assertThat(node.get("sumOfTargets").get(5).get("bucket").asString()).isEqualTo("UNPARSED");
        assertThat(node.get("displayRoundingNotes").isArray()).isTrue();
    }

    @Test
    void existingResultDirectoryIsAnInternalError() throws IOException {
        Files.createDirectories(temp.resolve("result"));

        assertThatThrownBy(() -> writer.write(model(), Set.of(Format.JSONL), Language.JA, temp))
                .isInstanceOf(FsaInternalException.class);
    }

    @Test
    void sharesAreInTheFixedOrder() throws IOException {
        writer.write(model(), Set.of(Format.JSONL), Language.JA, temp);

        List<JsonNode> shares = readJsonl(temp.resolve("result/shares.jsonl"));
        List<String> keys = shares.stream()
                .map(n -> n.get("target").asString() + "|" + text(n.get("featureId")) + text(n.get("bucket")) + "|"
                        + n.get("relativePath").asString())
                .toList();
        assertThat(keys).first().asString().startsWith("FEATURE|F1|");
        assertThat(keys).last().asString().startsWith("BUCKET|UNPARSED|");
        assertThat(shares.getFirst().propertyNames()).containsExactlyElementsOf(ReportRows.SHARE_COLUMNS);
    }
}
