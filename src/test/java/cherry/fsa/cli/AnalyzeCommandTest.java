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
import cherry.fsa.callgraph.ClasspathSpec;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.InputProblem;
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
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.IntermediateData;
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
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** エントリポイント定義の読み込みを差し替える入れ物。 */
    private interface EntrypointLoading {
        List<FeatureDefinition> loadEntrypoints(Path path);
    }

    /** 基盤コード定義の読み込みを差し替える入れ物（u4）。 */
    private interface PlatformLoading {
        List<PlatformRule> loadPlatformRules(Path path);
    }

    private PlatformLoading platformLoader = path -> List.of();
    private ProjectScanner projectScanner;
    private final AtomicInteger definitionsRead = new AtomicInteger();
    private final List<EffectiveSettings> createdSettings = new ArrayList<>();
    private final List<AllocationInput> allocationInputs = new ArrayList<>();

    private StructureAnalyzer structureAnalyzer;
    private CallGraphBuilder callGraphBuilder;
    private AllocationEngine allocationEngine;
    private final AtomicInteger runsCreated = new AtomicInteger();
    private final AtomicInteger reportsWritten = new AtomicInteger();
    private final AtomicInteger intermediateWrites = new AtomicInteger();
    private final List<Diagnostic> stageThreeDiagnostics = new ArrayList<>();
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
                        RUN,
                        "a.A",
                        "A.java",
                        1,
                        3,
                        new LineCounts(3, 0, 0),
                        List.of(),
                        ImplicitRole.ENTRY_POINT,
                        MethodUnit.Kind.METHOD,
                        true,
                        false)),
                List.of(),
                ParsedSources.empty(),
                List.of());
        callGraphBuilder = (structure, classpath) -> new CallGraph(
                List.of(),
                List.of(new UnresolvedCall(
                        "A.java:2:1", RUN, "x.y()", UnresolvedCall.Reason.NOT_IN_SOURCE, "A.java", 2)),
                List.of(),
                0,
                List.of());
        allocationEngine = AllocationEngine.create();
        projectScanner = request -> new ScanResult(
                List.of(new Module(".", Module.BuildSystem.NONE, Set.of(), false)),
                List.of(new SourceFile("A.java", ".", false, sourcePath)),
                List.of());
    }

    private AnalyzeCommand command() {
        ProjectScanner scanner = request -> projectScanner.scan(request);
        LineClassifier classifier = (file, content) -> new FileLineProfile(
                file.relativePath(),
                List.of(LineClass.CODE, LineClass.CODE, LineClass.CODE),
                new LineCounts(3, 0, 0),
                false,
                Set.of(),
                "",
                List.of(),
                null);
        ReachabilityAnalyzer reach = (graph, structure, features) -> new ReachResult(
                List.of(new FeatureReach("F1", RUN, ReachKind.ENTRY_POINT, 0, List.of(RUN))), List.of(), List.of());
        // u5：RunStore に中間データの書き出し（C5）を足したので、ラムダでなく偽物のクラスにした
        RunStore runStore = new RunStore() {
            @Override
            public Run createRun(EffectiveSettings settings, String sourceRunId) {
                runsCreated.incrementAndGet();
                createdSettings.add(settings);
                return new Run(
                        "20261128T100000Z-00000001",
                        settings.rulesetVersion(),
                        Instant.parse("2026-11-28T10:00:00Z"),
                        "test",
                        temp.resolve("out").resolve("20261128T100000Z-00000001"),
                        sourceRunId,
                        settings);
            }

            @Override
            public void writeIntermediate(
                    Run run,
                    ScanResult scan,
                    StructureResult structure,
                    CallGraph callGraph,
                    ReachResult reach,
                    List<FeatureDefinition> features,
                    List<AllocationInput.PlatformRuleInput> platformRules,
                    List<Diagnostic> diagnostics) {
                intermediateWrites.incrementAndGet();
            }

            @Override
            public void writeDiagnostics(Run run, List<Diagnostic> diagnostics) {
                stageThreeDiagnostics.addAll(diagnostics);
            }

            @Override
            public IntermediateData readIntermediate(Path runDirectory) {
                throw new UnsupportedOperationException("analyze does not read intermediate data");
            }

            @Override
            public void writeIntermediateFrom(
                    Run run, IntermediateData source, List<AllocationInput.PlatformRuleInput> platformRules) {
                throw new UnsupportedOperationException("analyze does not copy intermediate data");
            }
        };
        ReportWriter writer = (model, formats, language, directory) -> {
            reportsWritten.incrementAndGet();
            return List.of(directory.resolve("report.md"));
        };
        return new AnalyzeCommand(
                new DefinitionLoader() {
                    @Override
                    public List<FeatureDefinition> loadEntrypoints(Path path) {
                        definitionsRead.incrementAndGet();
                        return definitionLoader.loadEntrypoints(path);
                    }

                    @Override
                    public List<PlatformRule> loadPlatformRules(Path path) {
                        definitionsRead.incrementAndGet();
                        return platformLoader.loadPlatformRules(path);
                    }
                },
                scanner,
                runStore,
                classifier,
                (files, profiles, entrypoints) -> structureAnalyzer.analyze(files, profiles, entrypoints),
                (structure, classpath) -> callGraphBuilder.build(structure, classpath),
                reach,
                input -> {
                    allocationInputs.add(input);
                    return allocationEngine.allocate(input);
                },
                writer,
                Messages.create(),
                () -> verboseEnabled.set(true));
    }

    private int run(String... args) {
        CommandLine.IFactory factory = new CommandLine.IFactory() {
            @Override
            public <K> K create(Class<K> type) throws Exception {
                if (type == AnalyzeCommand.class) {
                    return type.cast(command());
                }
                if (type == ReportCommand.class) {
                    // u5 で足したサブコマンド。picocli が組み立てのときに作る（このテストでは動かさない）
                    return type.cast(new ReportCommand(
                            DefinitionLoader.create(),
                            RunStore.create(java.time.Clock.systemUTC(), new java.util.Random(1), "test"),
                            AllocationEngine.create(),
                            ReportWriter.create(Messages.create()),
                            Messages.create(),
                            () -> {}));
                }
                if (type == SuggestEntrypointsCommand.class) {
                    // u6 で足したサブコマンド。picocli が組み立てのときに作るため、引数のない作り方のない部品を渡す（このテストでは動かさない）
                    return type.cast(new SuggestEntrypointsCommand(
                            projectScanner,
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            EntrypointSuggester.create("test"),
                            Messages.create()));
                }
                return CommandLine.defaultFactory().create(type);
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
    void callGraphIsBuiltOnTheParserThreadWithTheExpandedClasspath() throws IOException {
        // u3（C3・FR3.11・NFR9.8）：展開した依存 JAR を ClasspathSpec で渡し、グラフ作りを構文解析の専用スレッドの上で呼ぶ
        Path jar = Files.writeString(temp.resolve("lib.jar"), "x");
        List<String> threads = new ArrayList<>();
        List<ClasspathSpec> classpaths = new ArrayList<>();
        CallGraphBuilder original = callGraphBuilder;
        callGraphBuilder = (structure, classpath) -> {
            threads.add(Thread.currentThread().getName());
            classpaths.add(classpath);
            return original.build(structure, classpath);
        };

        int code = analyze("--classpath", jar.toString());

        assertThat(code).isZero();
        assertThat(threads).containsExactly("fsa-parser");
        assertThat(classpaths)
                .containsExactly(new ClasspathSpec(List.of(jar.toAbsolutePath().normalize())));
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
                    Reconciliation.of(diff, Map.of(), List.of()),
                    List.of(),
                    List.of(),
                    Map.of());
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
        assertThat(out.toString())
                .contains(
                        "--platform",
                        "--config",
                        "--format",
                        "--allocation",
                        "--ruleset-version",
                        "--lang",
                        "--include-tests",
                        "--module",
                        "--exclude-module",
                        "--exclude",
                        "--classpath");
    }

    // ---- u4：設定・定義ファイル・モジュールの確かめの順番と、誤りの表示（BR6.1・BR6.2、NFR10.7・NFR10.8） ----

    @Test
    void settingsErrorStopsBeforeReadingDefinitions() {
        int code = analyze("--allocation", "RANDOM", "--format", "xml");

        assertThat(code).isEqualTo(1);
        assertThat(definitionsRead).hasValue(0);
        assertThat(runsCreated).hasValue(0);
        assertThat(err.toString())
                .contains("入力の誤り：出力の形式「xml」は使えません。", "  項目：--format")
                .contains("入力の誤り：按分方式「RANDOM」は使えません。", "  項目：--allocation");
    }

    @Test
    void errorsOfBothDefinitionFilesAreShownTogetherUpToTwenty() throws IOException {
        List<InputProblem> twelve = new ArrayList<>();
        for (int i = 1; i <= 12; i++) {
            twelve.add(new InputProblem(temp.resolve("e.yaml"), i, "features[" + i + "]", "理由E" + i, "直し方E" + i));
        }
        definitionLoader = path -> {
            throw FsaInputException.of(twelve);
        };
        platformLoader = path -> {
            throw FsaInputException.of(twelve.stream()
                    .map(p -> new InputProblem(temp.resolve("p.csv"), p.line(), "rules", "理由P" + p.line(), "直し方P"))
                    .toList());
        };
        Files.writeString(temp.resolve("p.csv"), "id,granularity,matchBy,pattern\n");

        int code = analyze("--platform", temp.resolve("p.csv").toString());

        assertThat(code).isEqualTo(1);
        String text = err.toString();
        assertThat(text).contains("入力の誤り：理由E1", "入力の誤り：理由E12", "入力の誤り：理由P1", "入力の誤り：理由P8");
        assertThat(text).doesNotContain("理由P9");
        assertThat(text).contains("ほかに 4 件の入力の誤りがあります");
        assertThat(text.lines().filter(l -> l.startsWith("入力の誤り：")).count()).isEqualTo(20);
        assertThat(runsCreated).hasValue(0);
    }

    @Test
    void moduleErrorAlsoCreatesNoRun() {
        projectScanner = request -> {
            throw FsaInputException.of(
                    List.of(new InputProblem(null, null, "--module", "モジュール「x」は検出されていません。", "見つかったモジュール：.")));
        };

        assertThat(analyze("--module", "x")).isEqualTo(1);
        assertThat(err.toString()).contains("モジュール「x」は検出されていません。", "  項目：--module");
        assertThat(runsCreated).hasValue(0);
    }

    @Test
    void controlCharactersAndLongValuesAreEscapedWhenShown() throws IOException {
        definitionLoader = path -> DefinitionLoader.create().loadEntrypoints(path);
        // YAML の二重引用符の中の \e は ESC（U+001B）。featureId の形の誤りの文に、その値が入る
        Files.writeString(
                temp.resolve("entrypoints.yaml"),
                "features:\n  - featureId: \"A\\e[2J" + "x".repeat(300) + "\"\n    entrypoints: [{method: a.A#run}]\n");

        int code = analyze();

        assertThat(code).isEqualTo(1);
        assertThat(err.toString()).doesNotContain(new String(new int[] {0x1B}, 0, 1));
        assertThat(err.toString()).contains("A\\u001B[2J").contains("…");
    }

    @Test
    void platformRulesAreHandedToTheAllocationInput() throws IOException {
        Files.writeString(temp.resolve("p.yaml"), "rules: []\n");
        platformLoader = path -> List.of(new PlatformRule(
                "rule-1",
                AllocationInput.PlatformRuleInput.Granularity.CLASS,
                AllocationInput.PlatformRuleInput.MatchBy.SUFFIX,
                "Util",
                path,
                2));

        int code = analyze("--platform", temp.resolve("p.yaml").toString());

        assertThat(code).isZero();
        assertThat(allocationInputs)
                .singleElement()
                .satisfies(input -> assertThat(input.platformRules())
                        .containsExactly(new AllocationInput.PlatformRuleInput(
                                "rule-1",
                                AllocationInput.PlatformRuleInput.Granularity.CLASS,
                                "Util",
                                AllocationInput.PlatformRuleInput.MatchBy.SUFFIX)));
    }

    @Test
    void settingsFromConfigAndArgumentsReachTheRunWithTheirSources() throws IOException {
        Files.writeString(
                temp.resolve("fsa.yaml"),
                "rulesetVersion: \"2.0\"\nlang: en\nexcludeModules: [web]\nformat: [jsonl]\nallocation: EQUAL_REACH\n");

        int code = analyze("--config", temp.resolve("fsa.yaml").toString(), "--ruleset-version", "3.0");

        assertThat(code).isZero();
        assertThat(createdSettings).singleElement().satisfies(s -> {
            assertThat(s.rulesetVersion()).isEqualTo("3.0");
            assertThat(s.reportLanguage()).isEqualTo("en");
            assertThat(s.excludeModules()).containsExactly("web");
            assertThat(s.sourceOfEachValue())
                    .containsEntry("rulesetVersion", EffectiveSettings.ValueSource.ARGUMENT)
                    .containsEntry("lang", EffectiveSettings.ValueSource.CONFIG)
                    .containsEntry("projectRoot", EffectiveSettings.ValueSource.ARGUMENT)
                    .containsEntry("format", EffectiveSettings.ValueSource.CONFIG);
        });
        // u5：形式の指定は ReportWriter にそのまま渡し、中間データも書く
        assertThat(reportsWritten).hasValue(1);
        assertThat(intermediateWrites).hasValue(1);
    }

    @Test
    void singleModuleIsShownAfterTheSummary() {
        projectScanner = request -> new ScanResult(
                List.of(new Module(".", Module.BuildSystem.NONE, Set.of(), false)),
                List.of(new SourceFile("A.java", ".", false, sourcePath)),
                List.of(Diagnostic.info(DiagnosticKind.SINGLE_MODULE, null, null, "no build definition")));

        assertThat(analyze()).isZero();
        assertThat(outLines()).hasSize(5);
        assertThat(outLines().get(4)).startsWith("モジュール：ビルド定義（pom.xml・settings.gradle(.kts)）がないため");

        out.getBuffer().setLength(0);
        projectScanner = request -> new ScanResult(
                List.of(Module.of(".", java.util.Set.of(Module.BuildSystem.MAVEN), false)),
                List.of(new SourceFile("A.java", ".", false, sourcePath)),
                List.of(Diagnostic.info(DiagnosticKind.SINGLE_MODULE, null, null, "no submodules")));
        assertThat(analyze()).isZero();
        assertThat(outLines().get(4)).startsWith("モジュール：ビルド定義にサブモジュールがないため");
    }

    // ---- u5：言語・中間データ・途中で失敗したとき（BR9.1・BR7.2、security-design.md 3） ----

    @Test
    void englishProgressAndSummaryWhenLangIsEn() {
        // FR5.6：言語に英語を指定すると、進み具合の3行と要約が英語で、整合の結果は OK / NG の文字
        int code = analyze("--lang", "en");

        assertThat(code).isZero();
        assertThat(outLines()).hasSize(4);
        assertThat(outLines().get(0)).isEqualTo("(1) Size measurement finished (1 files, 1 methods)");
        assertThat(outLines().get(1)).startsWith("(2) Reachability analysis finished");
        assertThat(outLines().get(2)).isEqualTo("(3) Allocation and output finished (reconciliation OK)");
        assertThat(outLines().get(3))
                .startsWith("Summary: reconciliation OK, unresolved calls 1, unparsed files 0, output ");
    }

    @Test
    void intermediateDataIsWrittenAndStageThreeDiagnosticsAreAppended() {
        int code = analyze("--allocation", "CALL_COUNT");

        assertThat(code).isZero();
        assertThat(intermediateWrites).hasValue(1);
        // 起点（ENTRY_POINT）は呼び出し回数 + 1 の重みなので、均等割りへの切り替えは起きない
        assertThat(stageThreeDiagnostics).isEmpty();
        assertThat(allocationInputs)
                .singleElement()
                .satisfies(input ->
                        assertThat(input.allocationMode()).isEqualTo(cherry.fsa.core.AllocationMode.CALL_COUNT));
    }

    @Test
    void failureAfterTheRunIsCreatedKeepsTheRunDirectoryAndExitsThree() {
        allocationEngine = input -> {
            throw new IllegalStateException("allocation broke");
        };

        int code = analyze();

        assertThat(code).isEqualTo(3);
        assertThat(err.toString())
                .contains("途中まで書いた実行のディレクトリを残しました：")
                .contains("20261128T100000Z-00000001")
                .contains("内部エラー：java.lang.IllegalStateException: allocation broke");
        assertThat(intermediateWrites).hasValue(1);
    }
}
