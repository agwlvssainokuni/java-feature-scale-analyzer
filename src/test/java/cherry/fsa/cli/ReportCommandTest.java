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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.allocation.Reconciliation;
import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.SixBucketCounts;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.Run;
import cherry.fsa.run.RunStore;
import cherry.fsa.scan.Module;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.suggest.EntrypointSuggester;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** report コマンドと、サブコマンド・終了コード・ターミナル表示（BR6・BR9、FR4.9・FR5.6・FR7.1・FR7.2）。 */
class ReportCommandTest {

    private static final MethodSignature PLACE = new MethodSignature("a.Ctl", "place", List.of());
    private static final MethodSignature CHECK = new MethodSignature("a.Ctl", "check", List.of());

    @TempDir
    Path temp;

    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();
    private RunStore runStore;
    private AllocationEngine allocationEngine = AllocationEngine.create();
    private ReportWriter reportWriter = ReportWriter.create(Messages.create());
    private Run source;
    private Path entrypoints;

    private static final List<FeatureDefinition> FEATURES = List.of(
            new FeatureDefinition("A", null, List.of(MethodSelector.parse("a.Ctl#place"))),
            new FeatureDefinition("B", null, List.of(MethodSelector.parse("a.Ctl#check"))));

    @BeforeEach
    void writeSourceRun() throws IOException {
        runStore = RunStore.create(
                Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC), new Random(7), "0.1.0");
        entrypoints = Files.writeString(temp.resolve("entrypoints.yaml"), """
                features:
                  - featureId: A
                    entrypoints: [{method: a.Ctl#place}]
                  - featureId: B
                    entrypoints: [{method: a.Ctl#check}]
                """);
        EffectiveSettings settings = new EffectiveSettings(
                EffectiveSettings.Command.ANALYZE,
                temp.resolve("project"),
                entrypoints,
                temp.resolve("out"),
                AllocationMode.EQUAL_REACH,
                "1.0",
                "ja",
                Map.of("allocation", EffectiveSettings.ValueSource.DEFAULT),
                null,
                null,
                Set.of("jsonl", "md"),
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
        source = runStore.createRun(settings);
        // place（code 9）を A は 2 か所、B は 1 か所から呼ぶ（CALL_COUNT で 6 と 3、EQUAL_REACH で 4.5 ずつ）
        runStore.writeIntermediate(
                source,
                new ScanResult(
                        List.of(new Module(".", Module.BuildSystem.NONE, Set.of(), false)),
                        List.of(new SourceFile("a/Ctl.java", ".", false, temp.resolve("Ctl.java"))),
                        List.of()),
                new StructureResult(
                        List.of(new FileMeasurement(
                                "a/Ctl.java",
                                new SixBucketCounts(new LineCounts(11, 0, 0), LineCounts.ZERO),
                                LineCounts.ZERO,
                                ParseStatus.PARSED,
                                null)),
                        List.of(
                                new MethodUnit(
                                        PLACE,
                                        "a.Ctl",
                                        "a/Ctl.java",
                                        1,
                                        9,
                                        new LineCounts(9, 0, 0),
                                        List.of(),
                                        ImplicitRole.ENTRY_POINT,
                                        MethodUnit.Kind.METHOD,
                                        true,
                                        false),
                                new MethodUnit(
                                        CHECK,
                                        "a.Ctl",
                                        "a/Ctl.java",
                                        10,
                                        11,
                                        new LineCounts(2, 0, 0),
                                        List.of(),
                                        ImplicitRole.ENTRY_POINT,
                                        MethodUnit.Kind.METHOD,
                                        true,
                                        false)),
                        List.of(),
                        ParsedSources.empty(),
                        List.of()),
                new CallGraph(
                        List.of(new CallSite("a/Ctl.java:10:5", CHECK, PLACE, "a/Ctl.java", 10, 5, 1)),
                        List.of(new UnresolvedCall(
                                "a/Ctl.java:3:5",
                                PLACE,
                                "x.y()",
                                UnresolvedCall.Reason.NOT_IN_SOURCE,
                                "a/Ctl.java",
                                3)),
                        List.of(),
                        0,
                        List.of()),
                new ReachResult(
                        List.of(
                                new FeatureReach("A", PLACE, ReachKind.DIRECT, 2, List.of(PLACE)),
                                new FeatureReach("B", PLACE, ReachKind.DIRECT, 1, List.of(PLACE)),
                                new FeatureReach("B", CHECK, ReachKind.ENTRY_POINT, 0, List.of(CHECK))),
                        List.of(),
                        List.of()),
                FEATURES,
                List.of(),
                List.of(Diagnostic.warning(DiagnosticKind.CALL_UNRESOLVED, "a/Ctl.java", 3, "x.y()")));
    }

    private int run(String... args) {
        Messages messages = Messages.create();
        CommandLine.IFactory factory = new CommandLine.IFactory() {
            @Override
            public <K> K create(Class<K> type) throws Exception {
                if (type == ReportCommand.class) {
                    return type.cast(new ReportCommand(
                            DefinitionLoader.create(),
                            runStore,
                            input -> allocationEngine.allocate(input),
                            reportWriter,
                            messages,
                            () -> {}));
                }
                if (type == AnalyzeCommand.class) {
                    return type.cast(new AnalyzeCommand(
                            DefinitionLoader.create(),
                            ProjectScanner.create(),
                            runStore,
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            CallGraphBuilder.create(List.of()),
                            ReachabilityAnalyzer.create(),
                            AllocationEngine.create(),
                            reportWriter,
                            messages,
                            () -> {}));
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
        return FsaCommandLine.execute(factory, messages, new PrintWriter(out), new PrintWriter(err), args);
    }

    private List<Path> runs() throws IOException {
        try (Stream<Path> list = Files.list(temp.resolve("out"))) {
            return list.sorted().toList();
        }
    }

    private Path newRun() throws IOException {
        List<Path> runs =
                runs().stream().filter(p -> !p.equals(source.runDirectory())).toList();
        assertThat(runs).hasSize(1);
        return runs.getFirst();
    }

    private static JsonNode json(Path file) throws IOException {
        return JsonMapper.shared().readTree(Files.readString(file));
    }

    @Test
    void callCountReportRecomputesFromIntermediateDataWithANewRunId() throws IOException {
        // FR4.9 の1つめの受け入れ基準：EQUAL_REACH で解析した中間データから、CALL_COUNT を指定して report
        String before = Files.readString(source.runDirectory().resolve("intermediate/run.json"));

        int code = run("report", "--run-dir", source.runDirectory().toString(), "--allocation", "CALL_COUNT");

        assertThat(code).isZero();
        Path run = newRun();
        assertThat(run.getFileName().toString()).isNotEqualTo(source.runId());
        JsonNode runJson = json(run.resolve("intermediate/run.json"));
        assertThat(runJson.get("sourceRunId").asString()).isEqualTo(source.runId());
        assertThat(runJson.get("settings").get("command").asString()).isEqualTo("report");
        assertThat(runJson.get("settings").get("allocation").asString()).isEqualTo("CALL_COUNT");
        assertThat(runJson.get("settings")
                        .get("sourceOfEachValue")
                        .get("allocation")
                        .asString())
                .isEqualTo("argument");
        assertThat(runJson.get("settings").get("sourceOfEachValue").get("lang").asString())
                .isEqualTo("sourceRun");
        assertThat(runJson.get("settings")
                        .get("sourceOfEachValue")
                        .get("projectRoot")
                        .asString())
                .isEqualTo("sourceRun");
        // 形式は元の実行の値（jsonl と md）
        String features = Files.readString(run.resolve("result/features.jsonl"));
        assertThat(features).contains("\"featureId\":\"A\",\"code\":\"6\"", "\"featureId\":\"B\",\"code\":\"5\"");
        assertThat(run.resolve("result/features.csv")).doesNotExist();
        String report = Files.readString(run.resolve("report.md"));
        assertThat(report).contains("- 元の実行ID：" + source.runId(), "- 按分方式：CALL_COUNT");
        assertThat(report).contains("| NOT_IN_SOURCE | 1 |");
        // 元の実行は変えない
        assertThat(Files.readString(source.runDirectory().resolve("intermediate/run.json")))
                .isEqualTo(before);
        assertThat(out.toString().lines().toList())
                .containsExactly("③按分と出力が終わりました（総量の整合 OK）", "要約：総量の整合 OK、未解決の呼び出し 1 件、解析不可のファイル 0 件、出力先 " + run);
    }

    @Test
    void differentEntrypointDefinitionAsksToRerunAnalyze() throws IOException {
        // FR4.9 の2つめの受け入れ基準
        Path changed = Files.writeString(
                temp.resolve("changed.yaml"),
                "features:\n  - featureId: A\n    entrypoints: [{method: a.Ctl#check}]\n");

        int code = run("report", "--run-dir", source.runDirectory().toString(), "--entrypoints", changed.toString());

        assertThat(code).isEqualTo(1);
        assertThat(err.toString()).contains("エントリポイント定義が解析したときと違います", "analyze を実行し直してください");
        assertThat(runs()).containsExactly(source.runDirectory());
    }

    @Test
    void sameDefinitionWrittenDifferentlyIsAccepted() throws IOException {
        Path json = Files.writeString(
                temp.resolve("same.json"),
                "{\"features\":[{\"featureId\":\"B\",\"entrypoints\":[{\"method\":\"a.Ctl#check\"}]},"
                        + "{\"featureId\":\"A\",\"entrypoints\":[{\"method\":\"a.Ctl#place\"}]}]}");

        assertThat(run("report", "--run-dir", source.runDirectory().toString(), "--entrypoints", json.toString()))
                .isZero();
        JsonNode runJson = json(newRun().resolve("intermediate/run.json"));
        assertThat(runJson.get("settings")
                        .get("sourceOfEachValue")
                        .get("entrypoints")
                        .asString())
                .isEqualTo("argument");
    }

    @Test
    void platformRulesGivenToReportAreUsedAndRecorded() throws IOException {
        Path platform =
                Files.writeString(temp.resolve("platform.yaml"), "rules:\n  - id: check\n    method: a.Ctl#check\n");

        assertThat(run(
                        "report",
                        "--run-dir",
                        source.runDirectory().toString(),
                        "--platform",
                        platform.toString(),
                        "--format",
                        "json"))
                .isZero();

        Path run = newRun();
        assertThat(Files.readString(run.resolve("intermediate/platform-rules.jsonl")))
                .contains("\"ruleId\":\"check\",\"granularity\":\"METHOD\",\"matchBy\":\"SIGNATURE\"");
        JsonNode result = json(run.resolve("result/result.json"));
        assertThat(result.get("buckets").get(0).get("code").asString()).isEqualTo("2");
    }

    @Test
    void englishSummaryAndReportWhenAskedForEnglish() throws IOException {
        // FR5.6 / FR5.5：言語に英語を指定すると、進み具合・要約・レポートの見出しが英語になり、数値は同じ
        assertThat(run("report", "--run-dir", source.runDirectory().toString(), "--lang", "en"))
                .isZero();

        Path run = newRun();
        assertThat(out.toString().lines().toList())
                .containsExactly(
                        "(3) Allocation and output finished (reconciliation OK)",
                        "Summary: reconciliation OK, unresolved calls 1, unparsed files 0, output " + run);
        assertThat(Files.readString(run.resolve("report.md")))
                .contains(
                        "## Reconciliation",
                        "## Size by feature",
                        "| A | 4.50 |",
                        "- Source run ID: " + source.runId());
    }

    @Test
    void ngExitsTwoAfterWritingEverythingAndShowsTheDifference() throws IOException {
        // FR4.8・FR7.2：1行を枠から落とすよう細工した按分
        allocationEngine = input -> {
            AllocationResult ok = AllocationEngine.create().allocate(input);
            return new AllocationResult(
                    ok.runId(),
                    ok.allocationMode(),
                    ok.shares(),
                    ok.perFeature(),
                    ok.buckets(),
                    ok.grandTotals(),
                    Reconciliation.of(FractionalCounts.of(new LineCounts(1, 0, 0)), Map.of(), List.of()),
                    List.of(),
                    List.of(),
                    Map.of());
        };

        int code = run("report", "--run-dir", source.runDirectory().toString());

        assertThat(code).isEqualTo(2);
        Path run = newRun();
        assertThat(run.resolve("report.md")).exists();
        assertThat(run.resolve("result/reconciliation.json")).exists();
        assertThat(out.toString()).contains("要約：総量の整合 NG（差 code 1、comment 0、blank 0）");
    }

    @Test
    void brokenMethodLinesInIntermediateDataExitOneInsteadOfReconciliationNg() throws IOException {
        // 按分と出力のコードのレビューの R-02：メソッドの inMethod を書き換えた中間データは、総量の整合 NG（2）ではなく入力の誤り（1）
        Path methods = source.runDirectory().resolve("intermediate/methods.jsonl");
        String original = Files.readString(methods);
        String rewritten = original.lines()
                .map(line -> line.contains("a.Ctl#place()")
                        ? line.replace("\"inMethod\":{\"code\":9", "\"inMethod\":{\"code\":50")
                        : line)
                .collect(java.util.stream.Collectors.joining("\n", "", "\n"));
        assertThat(rewritten).isNotEqualTo(original);
        Files.writeString(methods, rewritten);

        int code = run("report", "--run-dir", source.runDirectory().toString());

        assertThat(code).isEqualTo(1);
        assertThat(err.toString()).contains("files.jsonl", "inMethod", "a/Ctl.java");
        assertThat(out.toString()).doesNotContain("総量の整合 NG");
        assertThat(runs()).containsExactly(source.runDirectory());
    }

    @Test
    void failureWhileWritingResultsKeepsTheRunAndCanBeRetried() throws IOException {
        // FR7.2：予期しない内部エラーは終了コード 3。③で失敗しても中間データはそろっていて、report でやり直せる
        reportWriter = (model, formats, language, directory) -> {
            throw new IllegalStateException("disk full");
        };

        int code = run("report", "--run-dir", source.runDirectory().toString());

        assertThat(code).isEqualTo(3);
        Path broken = newRun();
        assertThat(err.toString())
                .contains("内部エラー：java.lang.IllegalStateException: disk full", "途中まで書いた実行のディレクトリを残しました：" + broken);
        assertThat(broken.resolve("intermediate/run.json")).exists();

        reportWriter = ReportWriter.create(Messages.create());
        assertThat(run("report", "--run-dir", broken.toString())).isZero();
    }

    @Test
    void missingRunDirectoryOrRunJsonIsAnInputError() throws IOException {
        assertThat(run("report", "--run-dir", temp.resolve("nothing").toString()))
                .isEqualTo(1);
        assertThat(err.toString()).contains("入力の誤り：実行のディレクトリがありません。");

        Files.delete(source.runDirectory().resolve("intermediate/run.json"));
        assertThat(run("report", "--run-dir", source.runDirectory().toString())).isEqualTo(1);
        assertThat(err.toString()).contains("途中で止まった");

        assertThat(run("report")).isEqualTo(1);
        assertThat(err.toString()).contains("必須の引数がありません：--run-dir");
    }

    @Test
    void unknownOrMissingSubcommandListsTheSubcommandsAndExitsOne() {
        // FR7.1 の受け入れ基準
        assertThat(run("summarize")).isEqualTo(1);
        assertThat(err.toString()).contains("知らないサブコマンドです：summarize", "analyze・suggest-entrypoints・report");
        err.getBuffer().setLength(0);

        assertThat(run()).isEqualTo(1);
        assertThat(err.toString()).contains("サブコマンドがありません", "analyze・suggest-entrypoints・report");
        err.getBuffer().setLength(0);

        assertThat(run("--no-such-option")).isEqualTo(1);
        assertThat(err.toString()).contains("知らない引数です：--no-such-option");
    }

    @Test
    void helpListsEveryOptionOfReport() {
        assertThat(run("report", "--help")).isZero();
        assertThat(out.toString())
                .contains(
                        "--run-dir",
                        "--entrypoints",
                        "--platform",
                        "--config",
                        "--output-dir",
                        "--format",
                        "--allocation",
                        "--ruleset-version",
                        "--lang");
        out.getBuffer().setLength(0);
        assertThat(run("--help")).isZero();
        assertThat(out.toString()).contains("analyze", "suggest-entrypoints", "report");
    }

    @Test
    void helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir() {
        assertThat(run("report", "--help")).isZero();
        String description = optionDescription(out.toString(), "--output-dir");
        assertThat(description).contains("--run-dir", "親").doesNotContain("元の実行と同じ出力先");
    }

    /** 色付けの制御文字（ANSI のエスケープ。ESC [ … の後に英字 1 文字）。picocli は端末と判断した環境（Windows の CI など）でこれを入れる。 */
    private static final Pattern ANSI_ESCAPE = Pattern.compile("\u001B\\[[0-9;?]*[ -/]*[@-~]");

    /**
     * ヘルプの出力から、オプションの行と、次のオプションの行の前までの折り返しの行をつないで返す。折り返しの行は、オプションの行より深く字下げされている。
     *
     * <p>色付けの制御文字を先に取り除き、オプションの行は「字下げの後に option で始まる行（短い名前 {@code -x, } が前に付いてもよい）」として探すので、色付けの有無や字下げの深さに左右されない。
     */
    private static String optionDescription(String help, String option) {
        String plain = ANSI_ESCAPE.matcher(help).replaceAll("");
        Pattern optionRow = Pattern.compile("^(?:-[^\\s,]+,\\s*)?" + Pattern.quote(option) + "(?![\\w-])");
        StringBuilder joined = new StringBuilder();
        boolean inOption = false;
        int optionIndent = 0;
        for (String line : plain.lines().toList()) {
            String trimmed = line.strip();
            int indent = line.length() - line.stripLeading().length();
            if (inOption) {
                if (trimmed.isEmpty() || indent <= optionIndent) {
                    break;
                }
                joined.append(trimmed);
            } else if (optionRow.matcher(trimmed).find()) {
                inOption = true;
                optionIndent = indent;
                joined.append(trimmed);
            }
        }
        assertThat(inOption).as("ヘルプに %s の行がある。ヘルプの出力：%n%s", option, help).isTrue();
        return joined.toString();
    }

    @Test
    void mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent() {
        EffectiveSettings requested = new EffectiveSettings(
                EffectiveSettings.Command.REPORT,
                temp.resolve("other"),
                null,
                temp.resolve("ignored"),
                AllocationMode.EQUAL_REACH,
                "1.0",
                "ja",
                Map.of(
                        "outputDir",
                        EffectiveSettings.ValueSource.DEFAULT,
                        "projectRoot",
                        EffectiveSettings.ValueSource.CONFIG),
                null,
                null,
                EffectiveSettings.DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());

        EffectiveSettings merged = ReportCommand.merge(requested, source.settings(), source.runDirectory());

        assertThat(merged.projectRoot()).isEqualTo(temp.resolve("project"));
        assertThat(merged.outputDir()).isEqualTo(source.runDirectory().getParent());
        assertThat(merged.formats()).containsExactlyInAnyOrder("jsonl", "md");
        assertThat(merged.sourceOfEachValue())
                .containsEntry("outputDir", EffectiveSettings.ValueSource.SOURCE_RUN)
                .containsEntry("projectRoot", EffectiveSettings.ValueSource.SOURCE_RUN)
                .containsEntry("format", EffectiveSettings.ValueSource.SOURCE_RUN);
        assertThat(merged.command()).isEqualTo(EffectiveSettings.Command.REPORT);
    }
}
