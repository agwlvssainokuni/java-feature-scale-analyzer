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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.callgraph.ClasspathSpec;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.Format;
import cherry.fsa.report.ReportModel;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.Run;
import cherry.fsa.run.RunStore;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanRequest;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/**
 * サブコマンド {@code analyze}（E1、BR10.1〜BR10.3）。部品をつなぐ順番（functional-spec.md WF1）はこのクラスだけが持つ（NFR8.3）。
 *
 * <p>標準出力には進み具合3行と要約だけを出し、ログの仕組みを通さない（observability-design.md 1）。
 */
@Command(
        name = "analyze",
        mixinStandardHelpOptions = true,
        versionProvider = ToolVersion.class,
        description = "プロジェクトを解析し、機能別のコード規模を出力します。")
public final class AnalyzeCommand implements Callable<Integer> {

    private static final Logger LOG = LoggerFactory.getLogger(AnalyzeCommand.class);

    /** 正常の終了コード。 */
    static final int EXIT_OK = 0;

    /** 総量の不整合の終了コード。 */
    static final int EXIT_RECONCILIATION_NG = 2;

    /** 既定の出力先。 */
    static final String DEFAULT_OUTPUT_DIR = "./fsa-out";

    @Spec
    private CommandSpec spec;

    @Option(names = "--project-root", required = true, paramLabel = "<path>", description = "解析するプロジェクトのルート")
    private Path projectRoot;

    @Option(names = "--entrypoints", required = true, paramLabel = "<path>", description = "エントリポイント定義（YAML）")
    private Path entrypoints;

    @Option(
            names = "--output-dir",
            paramLabel = "<path>",
            defaultValue = DEFAULT_OUTPUT_DIR,
            description = "出力先（既定：${DEFAULT-VALUE}）")
    private Path outputDir;

    @Option(names = "--verbose", description = "詳しいログを標準エラーに出す")
    private boolean verbose;

    private final DefinitionLoader definitionLoader;
    private final ProjectScanner projectScanner;
    private final RunStore runStore;
    private final LineClassifier lineClassifier;
    private final StructureAnalyzer structureAnalyzer;
    private final CallGraphBuilder callGraphBuilder;
    private final ReachabilityAnalyzer reachabilityAnalyzer;
    private final AllocationEngine allocationEngine;
    private final ReportWriter reportWriter;
    private final Messages messages;
    private final VerboseLogging verboseLogging;

    /**
     * 部品を受け取って作る（部品はインターフェースだけで受け取る。NFR8.4）。
     *
     * @param definitionLoader 定義の読み込み
     * @param projectScanner 対象ファイルの列挙
     * @param runStore 実行と実行ディレクトリ
     * @param lineClassifier 行の分類
     * @param structureAnalyzer 構造の解析
     * @param callGraphBuilder コールグラフ
     * @param reachabilityAnalyzer 到達
     * @param allocationEngine 按分
     * @param reportWriter 出力
     * @param messages 文言
     * @param verboseLogging 詳しいログの切り替え
     */
    public AnalyzeCommand(
            DefinitionLoader definitionLoader,
            ProjectScanner projectScanner,
            RunStore runStore,
            LineClassifier lineClassifier,
            StructureAnalyzer structureAnalyzer,
            CallGraphBuilder callGraphBuilder,
            ReachabilityAnalyzer reachabilityAnalyzer,
            AllocationEngine allocationEngine,
            ReportWriter reportWriter,
            Messages messages,
            VerboseLogging verboseLogging) {
        this.definitionLoader = Objects.requireNonNull(definitionLoader);
        this.projectScanner = Objects.requireNonNull(projectScanner);
        this.runStore = Objects.requireNonNull(runStore);
        this.lineClassifier = Objects.requireNonNull(lineClassifier);
        this.structureAnalyzer = Objects.requireNonNull(structureAnalyzer);
        this.callGraphBuilder = Objects.requireNonNull(callGraphBuilder);
        this.reachabilityAnalyzer = Objects.requireNonNull(reachabilityAnalyzer);
        this.allocationEngine = Objects.requireNonNull(allocationEngine);
        this.reportWriter = Objects.requireNonNull(reportWriter);
        this.messages = Objects.requireNonNull(messages);
        this.verboseLogging = Objects.requireNonNull(verboseLogging);
    }

    @Override
    public Integer call() {
        if (verbose) {
            verboseLogging.enable();
        }
        PrintWriter out = spec.commandLine().getOut();
        PrintWriter err = spec.commandLine().getErr();
        Language language = Language.JA;

        // WF1 1：設定を決める（BR10.1）
        EffectiveSettings settings = settings();
        LOG.debug("effective settings: {}", settings);

        // WF1 2・3：定義を読み、対象ファイルを列挙する（入力の誤りはここまでで見つける）
        List<FeatureDefinition> features = definitionLoader.loadEntrypoints(settings.entrypointsPath());
        ScanResult scan = projectScanner.scan(ScanRequest.of(settings.projectRoot()));

        // WF1 4：入力の検証が終わったので実行を作る
        Run run = runStore.createRun(settings);
        List<Diagnostic> diagnostics = new ArrayList<>(scan.diagnostics());

        // WF1 5：①規模計測
        Map<String, FileLineProfile> profiles = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            FileLineProfile profile = classify(file);
            profiles.put(file.relativePath(), profile);
            diagnostics.addAll(profile.diagnostics());
        }
        Set<MethodSelector> selectors = new LinkedHashSet<>();
        for (FeatureDefinition feature : features) {
            selectors.addAll(feature.entrypoints());
        }
        StructureResult structure = structureAnalyzer.analyze(scan.sourceFiles(), profiles, selectors);
        diagnostics.addAll(structure.diagnostics());
        out.println(messages.text(
                MessageKey.PROGRESS_MEASURE,
                language,
                structure.files().size(),
                structure.methods().size()));
        out.flush();

        // WF1 6：②到達解析
        CallGraph callGraph = callGraphBuilder.build(structure, ClasspathSpec.empty());
        diagnostics.addAll(callGraph.diagnostics());
        ReachResult reach = reachabilityAnalyzer.analyze(callGraph, structure, features);
        diagnostics.addAll(reach.diagnostics());
        for (FeatureDefinition feature : features) {
            for (MethodSelector selector : feature.entrypoints()) {
                boolean found = structure.methods().stream().anyMatch(m -> selector.matches(m.signature()));
                if (!found) {
                    // BR5.4：見つからない起点は警告して続ける
                    diagnostics.add(Diagnostic.warning(
                            DiagnosticKind.ENTRYPOINT_NOT_FOUND,
                            null,
                            null,
                            "no method matches entrypoint " + selector.text() + " of " + feature.featureId()));
                    err.println(messages.text(
                            MessageKey.WARNING_ENTRYPOINT_NOT_FOUND, language, feature.featureId(), selector.text()));
                }
            }
        }
        out.println(messages.text(
                MessageKey.PROGRESS_REACH,
                language,
                features.size(),
                callGraph.callSites().size()));
        out.flush();

        // WF1 7・8：③按分
        AllocationResult result = allocationEngine.allocate(allocationInput(run, features, profiles, structure, reach));
        diagnostics.addAll(result.diagnostics());

        // WF1 9：md を書く
        Map<DiagnosticKind, Integer> counts = new EnumMap<>(DiagnosticKind.class);
        for (Diagnostic diagnostic : diagnostics) {
            counts.merge(diagnostic.kind(), 1, Integer::sum);
            LOG.debug("diagnostic: {}", diagnostic);
        }
        reportWriter.write(
                new ReportModel(run.runId(), run.rulesetVersion(), run.toolVersion(), run.startedAt(), result, counts),
                Set.of(Format.MD),
                language,
                run.runDirectory());
        String status = result.reconciliation().status().name();
        out.println(messages.text(MessageKey.PROGRESS_ALLOCATE, language, status));

        // WF1 10・11：要約と終了コード
        long unparsed = structure.files().stream()
                .filter(f -> f.parseStatus() == ParseStatus.UNPARSED)
                .count();
        out.println(messages.text(
                MessageKey.SUMMARY,
                language,
                status,
                callGraph.unresolved().size(),
                unparsed,
                run.runDirectory().toString()));
        out.flush();
        return result.reconciliation().isOk() ? EXIT_OK : EXIT_RECONCILIATION_NG;
    }

    /** {@code --verbose} が付いているか（エラーの表示で使う）。 */
    boolean isVerbose() {
        return verbose;
    }

    private EffectiveSettings settings() {
        Map<String, EffectiveSettings.ValueSource> sources = new HashMap<>();
        sources.put("projectRoot", EffectiveSettings.ValueSource.ARGUMENT);
        sources.put("entrypoints", EffectiveSettings.ValueSource.ARGUMENT);
        boolean outputGiven = spec.commandLine().getParseResult().hasMatchedOption("--output-dir");
        sources.put(
                "outputDir",
                outputGiven ? EffectiveSettings.ValueSource.ARGUMENT : EffectiveSettings.ValueSource.DEFAULT);
        sources.put("allocation", EffectiveSettings.ValueSource.DEFAULT);
        sources.put("rulesetVersion", EffectiveSettings.ValueSource.DEFAULT);
        sources.put("lang", EffectiveSettings.ValueSource.DEFAULT);
        return new EffectiveSettings(
                EffectiveSettings.Command.ANALYZE,
                projectRoot.toAbsolutePath().normalize(),
                entrypoints.toAbsolutePath().normalize(),
                outputDir,
                AllocationMode.EQUAL_REACH,
                "1.0",
                "ja",
                sources);
    }

    /**
     * ファイルのバイト列を読んで行を分類する。読めなければ、行のない理由つきの分類にして続ける（BR5.2、NFR9.4）。
     *
     * <p>理由には例外の種類だけを入れ、絶対パスを含めない。
     */
    private FileLineProfile classify(SourceFile file) {
        byte[] content;
        try {
            content = Files.readAllBytes(file.absolutePath());
        } catch (IOException e) {
            LOG.debug("cannot read {}: {}", file.relativePath(), e.toString());
            return FileLineProfile.unreadable(
                    file.relativePath(), "cannot read file: " + e.getClass().getSimpleName());
        }
        return lineClassifier.classify(file, content);
    }

    /** ①②の結果から按分の入力を組み立てる（C1。platformRules は空）。 */
    private static AllocationInput allocationInput(
            Run run,
            List<FeatureDefinition> features,
            Map<String, FileLineProfile> profiles,
            StructureResult structure,
            ReachResult reach) {
        List<AllocationInput.FeatureInput> featureInputs = new ArrayList<>();
        for (FeatureDefinition feature : features) {
            featureInputs.add(new AllocationInput.FeatureInput(feature.featureId(), feature.description()));
        }
        List<AllocationInput.FileInput> files = new ArrayList<>();
        for (FileMeasurement file : structure.files()) {
            FileLineProfile profile = profiles.get(file.relativePath());
            if (profile == null) {
                throw new FsaInternalException("no line profile for " + file.relativePath());
            }
            files.add(new AllocationInput.FileInput(
                    file.relativePath(),
                    file.parseStatus(),
                    profile.totals(),
                    file.sixBucketCounts().outsideMethod(),
                    file.unattributed()));
        }
        List<AllocationInput.MethodInput> methods = new ArrayList<>();
        for (MethodUnit method : structure.methods()) {
            methods.add(new AllocationInput.MethodInput(
                    method.signature(),
                    method.relativePath(),
                    method.declaringType(),
                    method.annotations(),
                    method.implicitRole(),
                    method.inMethod()));
        }
        List<AllocationInput.ReachInput> reaches = new ArrayList<>();
        for (FeatureReach r : reach.reaches()) {
            reaches.add(new AllocationInput.ReachInput(r.featureId(), r.signature(), r.reachKind(), r.callCount()));
        }
        return new AllocationInput(
                run.runId(), AllocationMode.EQUAL_REACH, featureInputs, files, methods, reaches, List.of(), List.of());
    }
}
