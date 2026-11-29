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
package cherry.fsa.app;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.Fraction;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * try-with-resources の暗黙の {@code close()} と抽象メソッドの宣言を含むフィクスチャ {@code fixtures/allocation/close-abstract} で、総量の整合と、宣言と
 * {@code close()} の行が機能に入ることを確かめる end-to-end のテスト（implicit-close-abstract FR3.4・FR3.7）。
 *
 * <p>機能は OPEN（{@code App#open}）と SAVE（{@code App#save}）の 2 つ。期待値は、フィクスチャの行と按分の規則（BR2・BR3.1）から手で求めた正確な分数。
 *
 * <ul>
 *   <li>{@code Session#close()}：両方の try-with-resources の資源の暗黙の close() から（呼び出し回数は 1 と 1）。
 *   <li>{@code Store#load()}：抽象メソッドの宣言。OPEN から 1 回、SAVE から 2 回呼ぶ（CALL_COUNT で 1/3 と 2/3）。
 *   <li>{@code Store#save()}・{@code Hook#fire()}（ラムダだけで実装）は SAVE、{@code Gateway#send()}（実装なし）は OPEN。
 *   <li>{@code Gateway#stop()} と {@code Hooks#none()} は未到達。
 * </ul>
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(120)
class CloseAbstractEndToEndTest {

    private static final String P = "com.example.closeabs.";
    private static final String DIR = "src/main/java/com/example/closeabs/";

    @TempDir
    Path temp;

    private Path project;
    private Path outputDir;

    @BeforeEach
    void copyFixture() throws IOException, URISyntaxException {
        Path fixture = Path.of(CloseAbstractEndToEndTest.class
                .getResource("/fixtures/allocation/close-abstract")
                .toURI());
        project = temp.resolve("project");
        try (Stream<Path> paths = Files.walk(fixture)) {
            for (Path sourcePath : paths.toList()) {
                Path target = project.resolve(fixture.relativize(sourcePath).toString());
                if (Files.isDirectory(sourcePath)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(sourcePath, target);
                }
            }
        }
        outputDir = temp.resolve("out");
    }

    private int analyze(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                project.toString(),
                "--entrypoints",
                project.resolve("entrypoints.yaml").toString(),
                "--output-dir",
                outputDir.toString(),
                "--format",
                "jsonl,json,csv,md"));
        args.addAll(List.of(extra));
        return FsaApplication.run(args.toArray(String[]::new));
    }

    private Path onlyRun() throws IOException {
        try (Stream<Path> list = Files.list(outputDir)) {
            List<Path> runs = list.sorted().toList();
            assertThat(runs).hasSize(1);
            return runs.getFirst();
        }
    }

    private static List<JsonNode> jsonl(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8)
                .lines()
                .map(JsonMapper.shared()::readTree)
                .toList();
    }

    private static Fraction fraction(JsonNode node) {
        String text = node.asString();
        int slash = text.indexOf('/');
        return slash < 0
                ? new Fraction(new BigInteger(text), BigInteger.ONE)
                : new Fraction(new BigInteger(text.substring(0, slash)), new BigInteger(text.substring(slash + 1)));
    }

    /** 行き先ごとの code・comment・blank（{@code 機能の ID} か {@code 枠の名前} → {@code code/comment/blank}）。 */
    private static Map<String, String> targets(Path run) throws IOException {
        Map<String, String> values = new TreeMap<>();
        for (JsonNode node : jsonl(run.resolve("result/features.jsonl"))) {
            values.put(node.get("featureId").asString(), counts(node));
        }
        for (JsonNode node : jsonl(run.resolve("result/buckets.jsonl"))) {
            values.put(node.get("bucket").asString(), counts(node));
        }
        return values;
    }

    private static String counts(JsonNode node) {
        return node.get("code").asString() + " " + node.get("comment").asString() + " "
                + node.get("blank").asString();
    }

    /** メソッドの中の行の明細（{@code 行き先 シグネチャ} → {@code code/comment/blank}）。 */
    private static Map<String, String> inMethodShares(Path run) throws IOException {
        Map<String, String> values = new TreeMap<>();
        for (JsonNode node : jsonl(run.resolve("result/shares.jsonl"))) {
            if (node.get("lineScope").asString().equals("IN_METHOD")) {
                String target = node.get("target").asString().equals("FEATURE")
                        ? node.get("featureId").asString()
                        : node.get("bucket").asString();
                values.put(target + " " + node.get("signature").asString(), counts(node));
            }
        }
        return values;
    }

    /** FR3.7：各機能の合計 ＋ 各枠 ＝ 全体総量 が正確な分数で成り立つ（ツールの整合の判定とは別に、出力から足し直す）。 */
    private static void assertExactReconciliation(Path run) throws IOException {
        JsonNode reconciliation =
                JsonMapper.shared().readTree(Files.readString(run.resolve("result/reconciliation.json")));
        assertThat(reconciliation.get("status").asString()).isEqualTo("OK");
        List<JsonNode> rows = new ArrayList<>(jsonl(run.resolve("result/features.jsonl")));
        rows.addAll(jsonl(run.resolve("result/buckets.jsonl")));
        long[] files = {0, 0, 0};
        for (JsonNode file : jsonl(run.resolve("intermediate/files.jsonl"))) {
            files[0] += file.get("totals").get("code").asLong();
            files[1] += file.get("totals").get("comment").asLong();
            files[2] += file.get("totals").get("blank").asLong();
        }
        String[] kinds = {"code", "comment", "blank"};
        for (int i = 0; i < kinds.length; i++) {
            Fraction sum = Fraction.ZERO;
            for (JsonNode row : rows) {
                sum = sum.plus(fraction(row.get(kinds[i])));
            }
            assertThat(sum).as(kinds[i]).isEqualTo(Fraction.of(files[i]));
            assertThat(sum)
                    .as(kinds[i])
                    .isEqualTo(Fraction.of(
                            reconciliation.get("grandTotals").get(kinds[i]).asLong()));
        }
    }

    @Test
    void equalReachPutsTheDeclarationsAndCloseIntoTheFeatures() throws IOException {
        assertThat(analyze()).isZero();
        Path run = onlyRun();

        assertExactReconciliation(run);
        assertThat(targets(run))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "OPEN", "135/7 551/14 13/2",
                        "SAVE", "423/14 933/14 10",
                        "PLATFORM", "0 0 0",
                        "UNREACHED", "17/2 24 7/2",
                        "UNATTRIBUTED", "0 0 0",
                        "UNPARSED", "0 0 0"));
        assertThat(inMethodShares(run))
                .containsEntry("OPEN " + P + "Session#close()", "2 0 1/2")
                .containsEntry("SAVE " + P + "Session#close()", "2 0 1/2")
                .containsEntry("OPEN " + P + "Audit#log()", "1 0 1/2")
                .containsEntry("SAVE " + P + "Audit#log()", "1 0 1/2")
                .containsEntry("OPEN " + P + "Store#load()", "1/2 1/2 1/2")
                .containsEntry("SAVE " + P + "Store#load()", "1/2 1/2 1/2")
                .containsEntry("SAVE " + P + "Store#save()", "1 1 1")
                .containsEntry("OPEN " + P + "Gateway#send()", "1 0 1")
                .containsEntry("SAVE " + P + "Hook#fire()", "1 0 1")
                .containsEntry("UNREACHED " + P + "Gateway#stop()", "1 0 1")
                .containsEntry("UNREACHED " + P + "Hooks#none()", "3 0 1");
    }

    @Test
    void callCountPutsTheDeclarationsAndCloseIntoTheFeatures() throws IOException {
        assertThat(analyze("--allocation", "CALL_COUNT")).isZero();
        Path run = onlyRun();

        assertExactReconciliation(run);
        assertThat(targets(run))
                .containsExactlyInAnyOrderEntriesOf(Map.of(
                        "OPEN", "761/42 767/21 6",
                        "SAVE", "659/21 1459/21 21/2",
                        "PLATFORM", "0 0 0",
                        "UNREACHED", "17/2 24 7/2",
                        "UNATTRIBUTED", "0 0 0",
                        "UNPARSED", "0 0 0"));
        assertThat(inMethodShares(run))
                .containsEntry("OPEN " + P + "Session#close()", "2 0 1/2")
                .containsEntry("SAVE " + P + "Session#close()", "2 0 1/2")
                .containsEntry("OPEN " + P + "Store#load()", "1/3 1/3 1/3")
                .containsEntry("SAVE " + P + "Store#load()", "2/3 2/3 2/3")
                .containsEntry("SAVE " + P + "Store#save()", "1 1 1")
                .containsEntry("OPEN " + P + "Gateway#send()", "1 0 1")
                .containsEntry("SAVE " + P + "Hook#fire()", "1 0 1");
    }

    @Test
    void sameCallSiteInEdgesAndNoImplementationIsReadBackByReport(CapturedOutput output) throws IOException {
        assertThat(analyze()).isZero();
        Path run = onlyRun();
        String send = DIR + "App.java:24:21";

        // FR2.3：実装のない Gateway#send() は、宣言への辺と NO_IMPLEMENTATION の未解決の両方に出る
        List<JsonNode> callSites = jsonl(run.resolve("intermediate/callsites.jsonl"));
        List<JsonNode> unresolved = jsonl(run.resolve("intermediate/unresolved.jsonl"));
        assertThat(callSites)
                .filteredOn(n -> n.get("callSiteId").asString().equals(send))
                .extracting(n -> n.get("callee").asString() + " "
                        + n.get("dispatchTargetCount").asInt())
                .containsExactly(P + "Gateway#send() 1");
        assertThat(unresolved)
                .extracting(n ->
                        n.get("callSiteId").asString() + " " + n.get("reason").asString())
                .containsExactly(send + " NO_IMPLEMENTATION");
        // 要約の呼び出し箇所の数は callsites.jsonl の行（呼び出し箇所 ID を持つ記録）の数、未解決の件数は unresolved.jsonl の行の数（二重に数えない）
        assertThat(output.getOut())
                .contains("呼び出し箇所 " + callSites.size() + " 件", "未解決の呼び出し " + unresolved.size() + " 件");

        // report が中間データを読み直せて、整合は OK、未解決の件数は同じ
        int before = output.getOut().length();
        assertThat(FsaApplication.run(new String[] {"report", "--run-dir", run.toString()}))
                .isZero();
        String reportOut = output.getOut().substring(before);
        assertThat(reportOut).contains("総量の整合 OK", "未解決の呼び出し " + unresolved.size() + " 件");
        Path recomputed;
        try (Stream<Path> list = Files.list(outputDir)) {
            recomputed = list.filter(p -> !p.equals(run)).findFirst().orElseThrow();
        }
        assertExactReconciliation(recomputed);
        assertThat(targets(recomputed)).isEqualTo(targets(run));
        assertThat(Files.readString(recomputed.resolve("report.md"))).contains("未解決の呼び出し " + unresolved.size() + " 件");
    }
}
