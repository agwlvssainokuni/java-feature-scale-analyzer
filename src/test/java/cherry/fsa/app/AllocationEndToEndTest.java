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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.allocation.AllocationShare;
import cherry.fsa.allocation.Reconciliation;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.cli.AnalyzeCommand;
import cherry.fsa.cli.FsaCommandLine;
import cherry.fsa.cli.ReportCommand;
import cherry.fsa.cli.SuggestEntrypointsCommand;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.RunStore;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.suggest.EntrypointSuggester;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Clock;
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
import picocli.CommandLine;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;

/**
 * 按分と出力の end-to-end のテスト（u5 の functional-spec.md 6、cicd-pipeline.md 2）。マルチモジュールで基盤コード定義つきのフィクスチャ {@code allocation-e2e}
 * に対して analyze → report を動かす。
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(120)
class AllocationEndToEndTest {

    @TempDir
    Path temp;

    private Path project;
    private Path outputDir;

    @BeforeEach
    void copyFixture() throws IOException, URISyntaxException {
        Path fixture = Path.of(AllocationEndToEndTest.class
                .getResource("/fixtures/allocation/allocation-e2e")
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

    private List<String> analyzeArgs(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                project.toString(),
                "--entrypoints",
                project.resolve("entrypoints.yaml").toString(),
                "--platform",
                project.resolve("platform.yaml").toString(),
                "--output-dir",
                outputDir.toString(),
                "--format",
                "jsonl,json,csv,md"));
        args.addAll(List.of(extra));
        return args;
    }

    private int analyze(String... extra) {
        return FsaApplication.run(analyzeArgs(extra).toArray(String[]::new));
    }

    private int report(Path runDir, String... extra) {
        List<String> args = new ArrayList<>(List.of("report", "--run-dir", runDir.toString()));
        args.addAll(List.of(extra));
        return FsaApplication.run(args.toArray(String[]::new));
    }

    private List<Path> runs() throws IOException {
        try (Stream<Path> list = Files.list(outputDir)) {
            return list.sorted().toList();
        }
    }

    private Path newestRun(List<Path> before) throws IOException {
        List<Path> added = new ArrayList<>(runs());
        added.removeAll(before);
        assertThat(added).hasSize(1);
        return added.getFirst();
    }

    private static List<JsonNode> jsonl(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8)
                .lines()
                .map(JsonMapper.shared()::readTree)
                .toList();
    }

    private static List<Map<String, String>> csv(Path file) throws IOException {
        List<Map<String, String>> rows = new ArrayList<>();
        try (MappingIterator<Map<String, String>> iterator = new CsvMapper()
                .readerFor(Map.class)
                .with(CsvSchema.emptySchema().withHeader())
                .readValues(Files.readString(file, StandardCharsets.UTF_8))) {
            while (iterator.hasNext()) {
                rows.add(iterator.next());
            }
        }
        return rows;
    }

    /** 機能ごとの正確な値（featureId → code・comment・blank）。 */
    private static Map<String, String> featureValues(Path run) throws IOException {
        Map<String, String> values = new TreeMap<>();
        for (JsonNode node : jsonl(run.resolve("result/features.jsonl"))) {
            values.put(
                    node.get("featureId").asString(),
                    node.get("code").asString() + "/" + node.get("comment").asString() + "/"
                            + node.get("blank").asString());
        }
        return values;
    }

    /** ファイルの中身を、実行 ID と開始時刻を除いて比べられる形にする。 */
    private static Map<String, String> contents(Path run, String... runIds) throws IOException {
        Map<String, String> files = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(run)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                String text = Files.readString(file, StandardCharsets.UTF_8);
                for (String id : runIds) {
                    text = text.replace(id, "<runId>");
                }
                List<String> lines = text.lines()
                        .filter(l -> !l.contains("\"startedAt\"") && !l.startsWith("- 開始時刻"))
                        .toList();
                files.put(run.relativize(file).toString().replace('\\', '/'), String.join("\n", lines));
            }
        }
        return files;
    }

    @Test
    void analyzeWritesEveryFormatAndTheyAgree(CapturedOutput output) throws IOException {
        assertThat(analyze()).isZero();
        Path run = runs().getFirst();

        // FR5.2：jsonl・csv・json・md で機能ごとの値が一致する
        List<JsonNode> features = jsonl(run.resolve("result/features.jsonl"));
        List<Map<String, String>> featureRows = csv(run.resolve("result/features.csv"));
        JsonNode result = JsonMapper.shared().readTree(Files.readString(run.resolve("result/result.json")));
        String report = Files.readString(run.resolve("report.md"));
        assertThat(features)
                .extracting(n -> n.get("featureId").asString())
                .containsExactly("ORDER_CANCEL", "ORDER_PLACE");
        for (int i = 0; i < features.size(); i++) {
            JsonNode node = features.get(i);
            assertThat(featureRows.get(i).get("code"))
                    .isEqualTo(node.get("code").asString());
            assertThat(new BigDecimal(featureRows.get(i).get("codeDisplay")))
                    .isEqualByComparingTo(node.get("codeDisplay").decimalValue());
            assertThat(result.get("features").get(i).get("code").asString())
                    .isEqualTo(node.get("code").asString());
            assertThat(report)
                    .contains("| " + node.get("featureId").asString() + " | "
                            + featureRows.get(i).get("codeDisplay") + " | "
                            + featureRows.get(i).get("commentDisplay") + " | "
                            + featureRows.get(i).get("blankDisplay") + " |");
        }
        // 基盤（*Util と common のファイル）、DTO の未到達、末尾のコメントの未帰属、構文の誤りの解析不可が入り、整合は OK
        List<JsonNode> buckets = jsonl(run.resolve("result/buckets.jsonl"));
        assertThat(buckets)
                .allSatisfy(b -> assertThat(List.of(
                                b.get("code").asString(),
                                b.get("comment").asString(),
                                b.get("blank").asString()))
                        .as(b.get("bucket").asString())
                        .isNotEqualTo(List.of("0", "0", "0")));
        assertThat(report).contains("| util |", "| common |", "総合の判定：OK");
        assertThat(report).contains("| core/src/main/java/com/example/core/Broken.java |");
        assertThat(JsonMapper.shared()
                        .readTree(Files.readString(run.resolve("result/reconciliation.json")))
                        .get("status")
                        .asString())
                .isEqualTo("OK");
        assertThat(output.getOut().lines().toList()).hasSize(4);
        assertThat(output.getOut()).contains("要約：総量の整合 OK", "解析不可のファイル 1 件", "出力先 " + run);
    }

    @Test
    void everyIntermediateRecordHasRunIdAndRulesetVersion() throws IOException {
        // FR5.3 の受け入れ基準
        assertThat(analyze("--ruleset-version", "2.5")).isZero();
        Path run = runs().getFirst();
        String runId = run.getFileName().toString();

        List<Path> files;
        try (Stream<Path> list = Files.list(run.resolve("intermediate"))) {
            files = list.filter(p -> p.toString().endsWith(".jsonl")).sorted().toList();
        }
        assertThat(files).hasSize(9);
        for (Path file : files) {
            for (JsonNode node : jsonl(file)) {
                assertThat(node.get("runId").asString()).as(file.toString()).isEqualTo(runId);
                assertThat(node.get("rulesetVersion").asString())
                        .as(file.toString())
                        .isEqualTo("2.5");
            }
        }
        assertThat(jsonl(run.resolve("intermediate/files.jsonl")))
                .extracting(n -> n.get("module").asString())
                .contains("web", "core");
    }

    @Test
    void twoAnalysesMakeTwoDirectoriesWithTheSameBytesExceptRunIdAndStartedAt() throws IOException {
        // FR5.1・NFR3.2
        assertThat(analyze()).isZero();
        List<Path> afterFirst = runs();
        Map<String, String> firstBefore = contents(afterFirst.getFirst());
        assertThat(analyze()).isZero();

        List<Path> both = runs();
        assertThat(both).hasSize(2);
        Path first = afterFirst.getFirst();
        Path second = newestRun(afterFirst);
        String[] ids = {first.getFileName().toString(), second.getFileName().toString()};
        assertThat(contents(first)).isEqualTo(firstBefore);
        assertThat(contents(second, ids)).isEqualTo(contents(first, ids));
    }

    @Test
    void englishChangesTheWordsButNotTheNumbers(CapturedOutput output) throws IOException {
        // FR5.5・FR5.6：英語を指定すると6節の見出しと説明文、進み具合と要約が英語になり、数値は日本語の場合と同じ
        assertThat(analyze()).isZero();
        Path ja = runs().getFirst();
        int outLength = output.getOut().length();
        assertThat(analyze("--lang", "en")).isZero();
        Path en = newestRun(List.of(ja));

        String english = Files.readString(en.resolve("report.md"));
        assertThat(english.lines().filter(l -> l.startsWith("## ")).toList())
                .containsExactly(
                        "## Reconciliation",
                        "## Size by feature",
                        "## Platform and common code",
                        "## Unreached, unattributed and unparsed",
                        "## Items to review",
                        "## Method");
        assertThat(english.codePoints()
                        .filter(cp -> cp >= 0x3040 && cp <= 0x30FF)
                        .count())
                .isZero();
        assertThat(featureValues(en)).isEqualTo(featureValues(ja));
        List<String> tableRows = Files.readString(ja.resolve("report.md"))
                .lines()
                .filter(l -> l.startsWith("| ORDER_") || l.startsWith("| code |") || l.startsWith("| util |"))
                .toList();
        assertThat(tableRows).isNotEmpty();
        assertThat(english.lines().toList()).containsAll(tableRows);
        List<String> lines = output.getOut().substring(outLength).lines().toList();
        assertThat(lines.get(0)).startsWith("(1) Size measurement finished");
        assertThat(lines.get(2)).isEqualTo("(3) Allocation and output finished (reconciliation OK)");
        assertThat(lines.get(3)).startsWith("Summary: reconciliation OK, unresolved calls ");
    }

    @Test
    void reportRecomputesWithCallCountAndAnotherPlatformDefinition() throws IOException {
        // FR4.9：EQUAL_REACH で解析した中間データから、CALL_COUNT と別の基盤コード定義で report（ソースを読み直さない）
        assertThat(analyze()).isZero();
        Path source = runs().getFirst();
        // ソースを消しても report は動く
        try (Stream<Path> paths = Files.walk(project)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                Files.delete(file);
            }
        }

        assertThat(report(
                        source,
                        "--allocation",
                        "CALL_COUNT",
                        "--platform",
                        project.resolve("platform-util-only.csv").toString()))
                .isZero();
        Path recomputed = newestRun(List.of(source));

        JsonNode runJson = JsonMapper.shared().readTree(Files.readString(recomputed.resolve("intermediate/run.json")));
        assertThat(runJson.get("sourceRunId").asString())
                .isEqualTo(source.getFileName().toString());
        assertThat(Files.readString(recomputed.resolve("report.md")))
                .contains("- 元の実行ID：" + source.getFileName(), "- 按分方式：CALL_COUNT", "| util |")
                .doesNotContain("| common |");
        assertThat(Files.readString(recomputed.resolve("intermediate/platform-rules.jsonl")))
                .doesNotContain("common");
        assertThat(featureValues(recomputed)).isNotEqualTo(featureValues(source));
    }

    @Test
    void callCountReportMatchesCallCountAnalyzeAndRepeatsByteForByte() throws IOException {
        // NFR3.3：analyze と同じ方式の report で値が同じ。report を2回で同じ
        assertThat(analyze("--allocation", "CALL_COUNT")).isZero();
        Path analyzed = runs().getFirst();
        assertThat(analyze()).isZero();
        Path equal = newestRun(List.of(analyzed));

        assertThat(report(equal, "--allocation", "CALL_COUNT")).isZero();
        Path first = newestRun(List.of(analyzed, equal));
        assertThat(report(equal, "--allocation", "CALL_COUNT")).isZero();
        Path second = newestRun(List.of(analyzed, equal, first));

        assertThat(featureValues(first)).isEqualTo(featureValues(analyzed));
        String[] ids = {first.getFileName().toString(), second.getFileName().toString()};
        assertThat(contents(second, ids)).isEqualTo(contents(first, ids));
    }

    @Test
    void reportWithAnotherEntrypointDefinitionExitsOne(CapturedOutput output) throws IOException {
        assertThat(analyze()).isZero();
        Path source = runs().getFirst();
        Path changed = Files.writeString(
                temp.resolve("changed.yaml"),
                "features:\n  - featureId: ORDER_PLACE\n    entrypoints: [{method: com.example.web.OrderController#cancel}]\n");

        assertThat(report(source, "--entrypoints", changed.toString())).isEqualTo(1);
        assertThat(output.getErr()).contains("analyze を実行し直してください");
        assertThat(runs()).containsExactly(source);
        assertThat(report(
                        source,
                        "--entrypoints",
                        project.resolve("entrypoints.yaml").toString()))
                .isZero();
    }

    @Test
    void reconciliationNgWritesEverythingAndExitsTwo() throws IOException {
        // FR4.8 の受け入れ基準：1行を枠から落とすよう細工した按分
        AllocationEngine dropOneLine = input -> {
            AllocationResult ok = AllocationEngine.create().allocate(input);
            List<AllocationShare> shares = new ArrayList<>(ok.shares());
            AllocationShare first = shares.removeFirst();
            FractionalCounts diff = first.counts();
            return new AllocationResult(
                    ok.runId(),
                    ok.allocationMode(),
                    shares,
                    ok.perFeature(),
                    ok.buckets(),
                    ok.grandTotals(),
                    Reconciliation.of(diff, Map.of(), List.of()),
                    ok.equalSplitFallbacks(),
                    ok.diagnostics(),
                    ok.platformByRule());
        };
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();

        int code = execute(dropOneLine, ReportWriter.create(Messages.create()), out, err, analyzeArgs());

        assertThat(code).isEqualTo(2);
        Path run = runs().getFirst();
        for (String name : List.of(
                "report.md",
                "result/features.jsonl",
                "result/features.csv",
                "result/result.json",
                "result/reconciliation.json",
                "intermediate/run.json")) {
            assertThat(run.resolve(name)).as(name).exists();
        }
        assertThat(out.toString()).contains("要約：総量の整合 NG（差 code ");
        assertThat(Files.readString(run.resolve("report.md"))).contains("総合の判定：NG", "### 行き先ごとの合計（正確な値）");
    }

    @Test
    void failureInStepThreeLeavesIntermediateDataThatReportCanUse() throws IOException {
        ReportWriter failing = (model, formats, language, directory) -> {
            throw new IllegalStateException("cannot write results");
        };
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();

        int code = execute(AllocationEngine.create(), failing, out, err, analyzeArgs());

        assertThat(code).isEqualTo(3);
        Path broken = runs().getFirst();
        assertThat(err.toString()).contains("内部エラー：", "途中まで書いた実行のディレクトリを残しました");
        assertThat(broken.resolve("intermediate/run.json")).exists();
        assertThat(broken.resolve("report.md")).doesNotExist();

        assertThat(report(broken)).isZero();
        Path redone = newestRun(List.of(broken));
        assertThat(redone.resolve("report.md")).exists();
    }

    @Test
    void unknownSubcommandExitsOne(CapturedOutput output) {
        assertThat(FsaApplication.run(new String[] {"measure"})).isEqualTo(1);
        assertThat(output.getErr()).contains("知らないサブコマンドです：measure", "analyze・suggest-entrypoints・report");
    }

    /** 部品を差し替えて CLI を動かす（Spring を使わずに、本番と同じ部品をつなぐ）。 */
    private static int execute(
            AllocationEngine engine, ReportWriter writer, StringWriter out, StringWriter err, List<String> args) {
        Messages messages = Messages.create();
        RunStore runStore = RunStore.create(Clock.systemUTC(), new SecureRandom(), "0.1.0-test");
        CommandLine.IFactory factory = new CommandLine.IFactory() {
            @Override
            public <K> K create(Class<K> type) throws Exception {
                if (type == AnalyzeCommand.class) {
                    return type.cast(new AnalyzeCommand(
                            DefinitionLoader.create(),
                            ProjectScanner.create(),
                            runStore,
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            CallGraphBuilder.create(List.of()),
                            ReachabilityAnalyzer.create(),
                            engine,
                            writer,
                            messages,
                            () -> {}));
                }
                if (type == ReportCommand.class) {
                    return type.cast(
                            new ReportCommand(DefinitionLoader.create(), runStore, engine, writer, messages, () -> {}));
                }
                if (type == SuggestEntrypointsCommand.class) {
                    return type.cast(new SuggestEntrypointsCommand(
                            ProjectScanner.create(),
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            EntrypointSuggester.create("test"),
                            messages));
                }
                return CommandLine.defaultFactory().create(type);
            }
        };
        return FsaCommandLine.execute(
                factory, messages, new PrintWriter(out), new PrintWriter(err), args.toArray(String[]::new));
    }
}
