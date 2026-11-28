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
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.SixBucketCounts;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.definition.PlatformRule;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.ReportWriter;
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
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

/** analyze の流れと終了コードのテスト。部品は手で書いた偽物に差し替える（NFR8.4。モックのライブラリは使わない）。 */
class AnalyzeCommandTest {

    private static final MethodSignature RUN = new MethodSignature("a.A", "run", List.of());

    @TempDir
    Path temp;

    private Path sourcePath;

    // 偽物の振る舞いを差し替えるための入れ物
    private EntrypointLoading definitionLoader;

    /** エントリポイント定義の読み込みだけを差し替える入れ物（基盤コード定義は空）。 */
    private interface EntrypointLoading {
        List<FeatureDefinition> loadEntrypoints(Path path);
    }

    private StructureAnalyzer structureAnalyzer;
    private CallGraphBuilder callGraphBuilder;
    private AllocationEngine allocationEngine;
    private final AtomicInteger runsCreated = new AtomicInteger();
    private final AtomicInteger reportsWritten = new AtomicInteger();
    private final AtomicBoolean verboseEnabled = new AtomicBoolean();

    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();

    @BeforeEach
    void setUp() throws IOException {
        sourcePath = temp.resolve("A.java");
        Files.writeString(sourcePath, "a\nb\nc\n");
        definitionLoader = path -> List.of(new FeatureDefinition("F1", null, List.of(MethodSelector.parse("a.A#run"))));
        structureAnalyzer = (files, profiles, entrypoints) -> new StructureResult(
                List.of(new FileMeasurement(
                        "A.java",
                        new SixBucketCounts(new LineCounts(3, 0, 0), LineCounts.ZERO),
                        LineCounts.ZERO,
                        ParseStatus.PARSED,
                        null)),
                List.of(new MethodUnit(
                        RUN, "a.A", "A.java", 1, 3, new LineCounts(3, 0, 0), List.of(), ImplicitRole.ENTRY_POINT)),
                List.of(),
                ParsedSources.empty(),
                List.of());
        callGraphBuilder = (structure, classpath) -> new CallGraph(
                List.of(),
                List.of(new UnresolvedCall(
                        "A.java:2:1", RUN, "x.y()", UnresolvedCall.Reason.NOT_IN_SOURCE, "A.java", 2)),
                List.of());
        allocationEngine = AllocationEngine.create();
    }

    private AnalyzeCommand command() {
        ProjectScanner scanner = request -> new ScanResult(
                List.of(new Module(".", Module.BuildSystem.NONE)),
                List.of(new SourceFile("A.java", ".", false, sourcePath)),
                List.of());
        LineClassifier classifier = (file, content) -> new FileLineProfile(
                file.relativePath(),
                List.of(LineClass.CODE, LineClass.CODE, LineClass.CODE),
                new LineCounts(3, 0, 0),
                List.of());
        ReachabilityAnalyzer reach = (graph, structure, features) ->
                new ReachResult(List.of(new FeatureReach("F1", RUN, ReachKind.ENTRY_POINT, 0)), List.of(), List.of());
        RunStore runStore = settings -> {
            runsCreated.incrementAndGet();
            return new Run(
                    "20261128T100000Z-00000001",
                    settings.rulesetVersion(),
                    Instant.parse("2026-11-28T10:00:00Z"),
                    "test",
                    temp.resolve("out").resolve("20261128T100000Z-00000001"));
        };
        ReportWriter writer = (model, formats, language, directory) -> {
            reportsWritten.incrementAndGet();
            return List.of(directory.resolve("report.md"));
        };
        return new AnalyzeCommand(
                new DefinitionLoader() {
                    @Override
                    public List<FeatureDefinition> loadEntrypoints(Path path) {
                        return definitionLoader.loadEntrypoints(path);
                    }

                    @Override
                    public List<PlatformRule> loadPlatformRules(Path path) {
                        return List.of();
                    }
                },
                scanner,
                runStore,
                classifier,
                (files, profiles, entrypoints) -> structureAnalyzer.analyze(files, profiles, entrypoints),
                (structure, classpath) -> callGraphBuilder.build(structure, classpath),
                reach,
                input -> allocationEngine.allocate(input),
                writer,
                Messages.create(),
                () -> verboseEnabled.set(true));
    }

    private int run(String... args) {
        CommandLine.IFactory factory = new CommandLine.IFactory() {
            @Override
            public <K> K create(Class<K> type) throws Exception {
                return type == AnalyzeCommand.class
                        ? type.cast(command())
                        : CommandLine.defaultFactory().create(type);
            }
        };
        return FsaCommandLine.execute(factory, Messages.create(), new PrintWriter(out), new PrintWriter(err), args);
    }

    private int analyze(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                temp.toString(),
                "--entrypoints",
                temp.resolve("entrypoints.yaml").toString(),
                "--output-dir",
                temp.resolve("out").toString()));
        args.addAll(List.of(extra));
        return run(args.toArray(String[]::new));
    }

    private List<String> outLines() {
        return out.toString().lines().toList();
    }

    @Test
    void normalRunExitsZeroWithThreeProgressLinesAndSummary() {
        int code = analyze();

        assertThat(code).isZero();
        assertThat(outLines()).hasSize(4);
        assertThat(outLines().get(0)).startsWith("①規模計測が終わりました（ファイル 1 件、メソッド 1 件）");
        assertThat(outLines().get(1)).startsWith("②到達解析が終わりました");
        assertThat(outLines().get(2)).isEqualTo("③按分と出力が終わりました（総量の整合 OK）");
        assertThat(outLines().get(3))
                .startsWith("要約：総量の整合 OK、未解決の呼び出し 1 件、解析不可のファイル 0 件、出力先 ")
                .endsWith("20261128T100000Z-00000001");
        assertThat(err.toString()).isEmpty();
        assertThat(reportsWritten).hasValue(1);
    }

    @Test
    void inputErrorExitsOneWithExplanationAndCreatesNoRun() {
        definitionLoader = path -> {
            throw new FsaInputException(path, 3, "features[0].featureId", "featureId がありません。", "featureId を書いてください。");
        };

        int code = analyze();

        assertThat(code).isEqualTo(1);
        assertThat(err.toString())
                .contains("入力の誤り：featureId がありません。", "行：3", "項目：features[0].featureId", "直し方：featureId を書いてください。");
        assertThat(out.toString()).isEmpty();
        assertThat(runsCreated).hasValue(0);
    }

    @Test
    void reconciliationNgExitsTwoAfterWritingOutput() {
        allocationEngine = input -> {
            AllocationResult ok = AllocationEngine.create().allocate(input);
            FractionalCounts diff = FractionalCounts.of(new LineCounts(1, 0, 0));
            return new AllocationResult(
                    ok.runId(),
                    ok.allocationMode(),
                    ok.shares(),
                    ok.perFeature(),
                    ok.buckets(),
                    ok.grandTotals(),
                    Reconciliation.of(diff),
                    List.of(),
                    List.of());
        };

        int code = analyze();

        assertThat(code).isEqualTo(2);
        assertThat(reportsWritten).hasValue(1);
        assertThat(outLines().get(3)).startsWith("要約：総量の整合 NG");
    }

    @Test
    void componentFailureExitsThreeAndShowsStackTraceOnlyWhenVerbose() {
        structureAnalyzer = (files, profiles, entrypoints) -> {
            throw new IllegalStateException("broken component");
        };

        int quiet = analyze();
        String quietErr = err.toString();
        err.getBuffer().setLength(0);
        int verbose = analyze("--verbose");

        assertThat(quiet).isEqualTo(3);
        assertThat(quietErr)
                .contains("内部エラー：java.lang.IllegalStateException: broken component")
                .doesNotContain("\tat ");
        assertThat(verbose).isEqualTo(3);
        assertThat(err.toString()).contains("\tat ");
    }

    @Test
    void unknownOptionOrSpringPropertyExitsOne() {
        assertThat(analyze("--no-such-option")).isEqualTo(1);
        assertThat(err.toString()).contains("知らない引数です：--no-such-option");
        err.getBuffer().setLength(0);

        // 引数を Spring の設定値として読ませない（NFR7.4）
        assertThat(analyze("--spring.main.banner-mode=console")).isEqualTo(1);
        assertThat(err.toString()).contains("知らない引数です：--spring.main.banner-mode=console");
        assertThat(runsCreated).hasValue(0);
    }

    @Test
    void missingRequiredOptionOrSubcommandExitsOne() {
        assertThat(run("analyze", "--project-root", temp.toString())).isEqualTo(1);
        assertThat(err.toString()).contains("必須の引数がありません：--entrypoints");
        err.getBuffer().setLength(0);

        assertThat(run()).isEqualTo(1);
        assertThat(err.toString()).contains("サブコマンドがありません");
        assertThat(out.toString()).isEmpty();
    }

    @Test
    void verboseDoesNotChangeStandardOutput() {
        analyze();
        String plain = out.toString();
        out.getBuffer().setLength(0);

        int code = analyze("--verbose");

        assertThat(code).isZero();
        assertThat(out.toString()).isEqualTo(plain);
        assertThat(verboseEnabled).isTrue();
    }

    @Test
    void missingEntrypointIsWarnedOnStandardErrorAndAnalysisContinues() {
        definitionLoader = path -> List.of(
                new FeatureDefinition("F1", null, List.of(MethodSelector.parse("a.A#run"))),
                new FeatureDefinition("F2", null, List.of(MethodSelector.parse("a.A#missing()"))));

        int code = analyze();

        assertThat(code).isZero();
        assertThat(err.toString()).contains("警告：機能 F2 の起点 a.A#missing() に当てはまるメソッドがありません");
        assertThat(outLines()).hasSize(4);
    }

    @Test
    void helpAndVersionExitZero() {
        assertThat(run("--version")).isZero();
        assertThat(out.toString()).startsWith("fsa ");
        assertThat(run("analyze", "--help")).isZero();
        assertThat(out.toString()).contains("--project-root", "--entrypoints", "--output-dir", "--verbose");
    }
}
