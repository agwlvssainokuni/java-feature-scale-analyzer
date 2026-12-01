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
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.definition.PlatformRule;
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
import cherry.fsa.scan.Module;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanRequest;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/**
 * サブコマンド {@code analyze}（E1、BR10.1〜BR10.3・BR9）。部品をつなぐ順番（functional-spec.md WF1）はこのクラスだけが持つ（NFR8.3）。
 *
 * <p>標準出力には進み具合3行と要約だけを --lang の言語で出し、ログの仕組みを通さない（observability-design.md 1）。書く順は、実行のディレクトリ → 中間データ（run.json を最後に） → ③の診断の追記 → 結果（reconciliation.json を最後に）（security-design.md 3）。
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

    /** picocli が組み立てのときに入れる（call より前に必ず入る）。 */
    @Spec
    private @Nullable CommandSpec spec;

    // 値は文字列で受け取り、SettingsResolver が設定ファイルの値と同じ決まりで確かめる（BR5.3）。
    // --project-root と --entrypoints は設定ファイルでも渡せるので、picocli の必須にはせず、決めた後で確かめる（BR5.4）。
    // オプションのフィールドは、指定されなければ null のまま（arguments() が指定されたものだけを渡す）

    @Option(
            names = "--project-root",
            paramLabel = "<path>",
            description = "解析するプロジェクトのルート（必須。設定ファイルの projectRoot でもよい）")
    private @Nullable String projectRoot;

    @Option(
            names = "--entrypoints",
            paramLabel = "<path>",
            description = "エントリポイント定義（YAML / JSON。必須。設定ファイルの entrypoints でもよい）")
    private @Nullable String entrypoints;

    @Option(names = "--platform", paramLabel = "<path>", description = "基盤コード定義（YAML / JSON / CSV）")
    private @Nullable String platform;

    @Option(names = "--config", paramLabel = "<path>", description = "設定ファイル（YAML / JSON）。引数が優先する")
    private @Nullable String config;

    @Option(names = "--output-dir", paramLabel = "<path>", description = "出力先（既定：./fsa-out）")
    private @Nullable String outputDir;

    @Option(
            names = "--format",
            paramLabel = "<formats>",
            description = "出力の形式。jsonl・json・csv・md のカンマ区切り（既定：jsonl,csv,md）")
    private @Nullable String format;

    @Option(
            names = "--allocation",
            paramLabel = "<mode>",
            description = "按分方式。EQUAL_REACH か CALL_COUNT（既定：EQUAL_REACH）")
    private @Nullable String allocation;

    @Option(names = "--ruleset-version", paramLabel = "<version>", description = "ルールのバージョン（既定：1.0）")
    private @Nullable String rulesetVersion;

    @Option(names = "--lang", paramLabel = "<lang>", description = "レポートとターミナル表示の言語。ja か en（既定：ja）")
    private @Nullable String lang;

    @Option(names = "--include-tests", description = "テストコード（src/test など）も数える")
    private boolean includeTests;

    @Option(names = "--module", paramLabel = "<module>", description = "対象のモジュール（くり返し指定できる。入れ子のモジュールを含む）")
    private @Nullable List<String> modules;

    @Option(names = "--exclude-module", paramLabel = "<module>", description = "外すモジュール（くり返し指定できる。入れ子のモジュールを含む）")
    private @Nullable List<String> excludeModules;

    @Option(
            names = "--exclude",
            paramLabel = "<glob>",
            description = "外すパターン（くり返し指定できる。既定の **/build/**・**/target/** に足す）")
    private @Nullable List<String> exclude;

    @Option(
            names = "--classpath",
            paramLabel = "<paths>",
            description = "依存 JAR かそのディレクトリ（OS のパスの区切りで並べる。ディレクトリは直下の *.jar）")
    private @Nullable List<String> classpath;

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
        CommandSpec commandSpec = Objects.requireNonNull(spec);
        PrintWriter out = commandSpec.commandLine().getOut();
        PrintWriter err = commandSpec.commandLine().getErr();

        // 入力の確かめは 設定 → 定義ファイル → モジュール の順に行い、すべて通ってから実行のディレクトリを作る（BR6.2、NFR10.8）。
        // それぞれの段階の誤りは FsaInputException（最大 20 件）として FsaCommandLine が標準エラーに書き、終了コード 1 にする

        // WF1 1〜3：引数と設定ファイルから設定を決める（BR5.1〜BR5.5）。誤りがあれば定義ファイルは読まない
        SettingsResolver.Result resolved = SettingsResolver.resolve(
                EffectiveSettings.Command.ANALYZE, arguments(), Path.of("").toAbsolutePath());
        EffectiveSettings settings = resolved.settings();
        Language language = Language.of(settings.reportLanguage());
        SummaryPrinter printer = new SummaryPrinter(messages, language, out);
        LOG.debug("effective settings: {}", settings);

        // WF1 4：エントリポイント定義と基盤コード定義を読む。2つのファイルの誤りを合わせて数える（BR6.1）
        Definitions definitions = loadDefinitions(settings);

        // WF1 5：モジュールを検出して選び、対象ファイルを列挙する
        // analyze では、SettingsResolver が対象ルートとエントリポイント定義がなければ入力の誤りにする
        ScanResult scan = projectScanner.scan(new ScanRequest(
                Objects.requireNonNull(settings.projectRoot()),
                settings.modules(),
                settings.excludeModules(),
                settings.exclude(),
                settings.includeTests()));

        // WF1 1：入力の確かめが終わったので実行のディレクトリを作る（BR7.1）
        Run run = runStore.createRun(settings);
        try {
            return analyze(run, settings, definitions, scan, resolved.diagnostics(), printer, err, language);
        } catch (RuntimeException e) {
            // 途中で失敗しても実行のディレクトリは消さずに残し、そのパスを示す（security-design.md 3）
            err.println(messages.text(
                    MessageKey.ERROR_RUN_DIRECTORY_KEPT,
                    language,
                    run.runDirectory().toString()));
            err.flush();
            throw e;
        }
    }

    private int analyze(
            Run run,
            EffectiveSettings settings,
            Definitions definitions,
            ScanResult scan,
            List<Diagnostic> settingDiagnostics,
            SummaryPrinter printer,
            PrintWriter err,
            Language language) {
        List<FeatureDefinition> features = definitions.features();
        List<Diagnostic> diagnostics = new ArrayList<>(settingDiagnostics);
        diagnostics.addAll(scan.diagnostics());

        // ①規模計測
        Map<String, FileLineProfile> profiles = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            FileLineProfile profile = classify(lineClassifier, file);
            profiles.put(file.relativePath(), profile);
            diagnostics.addAll(profile.diagnostics());
        }
        Set<MethodSelector> selectors = new LinkedHashSet<>();
        for (FeatureDefinition feature : features) {
            selectors.addAll(feature.entrypoints());
        }
        StructureResult structure = structureAnalyzer.analyze(scan.sourceFiles(), profiles, selectors);
        diagnostics.addAll(structure.diagnostics());
        printer.measured(structure.files().size(), structure.methods().size());

        // ②到達解析
        // 依存 JAR は --classpath を展開したもの（FR3.11）。グラフ作り（構文木の走査と型の解決）は、構文解析の専用スレッドの上で呼ぶ（NFR9.8）
        ClasspathSpec classpath = new ClasspathSpec(settings.classpath());
        CallGraph callGraph = structure.parsed().onParserThread(() -> callGraphBuilder.build(structure, classpath));
        diagnostics.addAll(callGraph.diagnostics());
        ReachResult reach = reachabilityAnalyzer.analyze(callGraph, structure, features);
        diagnostics.addAll(reach.diagnostics());
        for (FeatureDefinition feature : features) {
            for (MethodSelector selector : feature.entrypoints()) {
                boolean found = structure.methods().stream().anyMatch(m -> selector.matches(m.signature()));
                if (!found) {
                    // BR3.3：見つからない起点は警告して続ける。定義ファイルの値は表示の前に加工する（NFR10.7）
                    String shown = DisplayText.quote(selector.text());
                    diagnostics.add(Diagnostic.warning(
                            DiagnosticKind.ENTRYPOINT_NOT_FOUND,
                            null,
                            null,
                            "no method matches entrypoint " + shown + " of " + DisplayText.quote(feature.featureId())));
                    err.println(messages.text(
                            MessageKey.WARNING_ENTRYPOINT_NOT_FOUND,
                            language,
                            DisplayText.quote(feature.featureId()),
                            shown));
                }
            }
        }
        printer.reached(features.size(), callGraph.callSites().size());

        // WF1 2：①②の後で中間データを書く（run.json を最後に。BR7.2）
        List<PlatformRuleInput> platformRules =
                definitions.platformRules().stream().map(PlatformRule::toInput).toList();
        runStore.writeIntermediate(run, scan, structure, callGraph, reach, features, platformRules, diagnostics);

        // WF1 3：按分（BR1〜BR5）。③の段階の診断は diagnostics.jsonl に足す
        AllocationResult result = allocationEngine.allocate(allocationInput(
                run, settings.allocationMode(), definitions, platformRules, profiles, structure, reach));
        runStore.writeDiagnostics(run, result.diagnostics());
        diagnostics.addAll(result.diagnostics());
        for (Diagnostic diagnostic : diagnostics) {
            LOG.debug("diagnostic: {}", diagnostic);
        }

        // WF1 4：選んだ形式で書く（reconciliation.json は必ず。BR8.1）
        Map<UnresolvedCall.Reason, Integer> unresolvedCounts = new EnumMap<>(UnresolvedCall.Reason.class);
        List<UnresolvedCall> samples = ReportModels.samples(callGraph.unresolved(), unresolvedCounts);
        List<ReportModel.UnparsedFile> unparsed = new ArrayList<>();
        for (FileMeasurement file : structure.files()) {
            if (file.parseStatus() == ParseStatus.UNPARSED) {
                unparsed.add(new ReportModel.UnparsedFile(
                        file.relativePath(), file.parseFailureReason() == null ? "" : file.parseFailureReason()));
            }
        }
        ReportModel model = ReportModels.of(run, result, diagnostics, unresolvedCounts, samples, unparsed);
        reportWriter.write(model, formats(settings), language, run.runDirectory());
        printer.allocated(result);

        // WF1 5：要約と終了コード（整合が NG なら 2。BR4.3）
        printer.summary(result, callGraph.unresolved().size(), unparsed.size(), run.runDirectory());
        singleModuleLine(scan).ifPresent(printer::line);
        runStore.writeDiagnostics(run, SummaryPrinter.fallbackDiagnostics(messages));
        return result.reconciliation().isOk() ? EXIT_OK : EXIT_RECONCILIATION_NG;
    }

    /**
     * 設定の形式の名前を、出力の形式にする（書かれた順）。
     *
     * @param settings 設定
     * @return 出力の形式
     */
    static Set<Format> formats(EffectiveSettings settings) {
        Set<Format> formats = new LinkedHashSet<>();
        for (String name : settings.formats()) {
            formats.add(Format.valueOf(name.toUpperCase(Locale.ROOT)));
        }
        return formats;
    }

    /**
     * エントリポイント定義と基盤コード定義（{@code --platform} があれば）。
     *
     * @param features 機能の一覧
     * @param platformRules 基盤コードの規則
     */
    private record Definitions(List<FeatureDefinition> features, List<PlatformRule> platformRules) {}

    /** 2つの定義ファイルを読み、両方の誤りを合わせて1つの入力の誤りにする（BR6.1）。 */
    private Definitions loadDefinitions(EffectiveSettings settings) {
        List<FsaInputException> errors = new ArrayList<>();
        List<FeatureDefinition> features = List.of();
        List<PlatformRule> rules = List.of();
        try {
            features = definitionLoader.loadEntrypoints(Objects.requireNonNull(settings.entrypointsPath()));
        } catch (FsaInputException e) {
            errors.add(e);
        }
        if (settings.platformPath() != null) {
            try {
                rules = definitionLoader.loadPlatformRules(settings.platformPath());
            } catch (FsaInputException e) {
                errors.add(e);
            }
        }
        if (!errors.isEmpty()) {
            throw FsaInputException.combine(errors);
        }
        return new Definitions(features, rules);
    }

    /** ルート直下を1つのモジュールとして扱ったときに、要約の次に出す行（FR1.1 の2つめの受け入れ基準）。 */
    private static Optional<MessageKey> singleModuleLine(ScanResult scan) {
        boolean single = scan.diagnostics().stream().anyMatch(d -> d.kind() == DiagnosticKind.SINGLE_MODULE);
        if (!single) {
            return Optional.empty();
        }
        boolean noBuildFile = scan.modules().stream()
                .filter(m -> m.modulePath().equals(Module.ROOT))
                .allMatch(m -> m.buildSystems().isEmpty());
        return Optional.of(
                noBuildFile
                        ? MessageKey.SUMMARY_SINGLE_MODULE_NO_BUILD_FILE
                        : MessageKey.SUMMARY_SINGLE_MODULE_NO_SUBMODULES);
    }

    /** {@code --verbose} が付いているか（エラーの表示で使う）。 */
    boolean isVerbose() {
        return verbose;
    }

    /** 引数で指定された値（E4 のキーと config）。指定されなかったものは入れない。 */
    private Map<String, Object> arguments() {
        Map<String, Object> values = new HashMap<>();
        putIfPresent(values, "projectRoot", projectRoot);
        putIfPresent(values, "entrypoints", entrypoints);
        putIfPresent(values, "platform", platform);
        putIfPresent(values, "config", config);
        putIfPresent(values, "outputDir", outputDir);
        putIfPresent(values, "format", format);
        putIfPresent(values, "allocation", allocation);
        putIfPresent(values, "rulesetVersion", rulesetVersion);
        putIfPresent(values, "lang", lang);
        if (includeTests) {
            values.put("includeTests", true);
        }
        putIfPresent(values, "modules", modules);
        putIfPresent(values, "excludeModules", excludeModules);
        putIfPresent(values, "exclude", exclude);
        putIfPresent(values, "classpath", classpath);
        return values;
    }

    private static void putIfPresent(Map<String, Object> values, String key, @Nullable Object value) {
        if (value != null) {
            values.put(key, value);
        }
    }

    /**
     * ファイルのバイト列を読んで行を分類する。読めなければ、行のない理由つきの分類にして続ける（BR5.2、NFR9.4）。
     *
     * <p>理由には例外の種類だけを入れ、絶対パスを含めない。suggest-entrypoints も同じ読み方で使う（解析の対象のソースは上限を設けずに読む）。
     *
     * @param lineClassifier 行の分類
     * @param file 対象のファイル
     * @return 行の分類
     */
    static FileLineProfile classify(LineClassifier lineClassifier, SourceFile file) {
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

    /** ①②の結果から按分の入力を組み立てる（C1。基盤コード定義と型のアノテーションも渡す）。 */
    private static AllocationInput allocationInput(
            Run run,
            AllocationMode allocationMode,
            Definitions definitions,
            List<PlatformRuleInput> platformRules,
            Map<String, FileLineProfile> profiles,
            StructureResult structure,
            ReachResult reach) {
        List<AllocationInput.FeatureInput> featureInputs = new ArrayList<>();
        for (FeatureDefinition feature : definitions.features()) {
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
        List<AllocationInput.TypeAnnotationInput> types = new ArrayList<>();
        for (TypeUnit type : structure.types()) {
            types.add(new AllocationInput.TypeAnnotationInput(type.fqcn(), type.relativePath(), type.annotations()));
        }
        return new AllocationInput(
                run.runId(), allocationMode, featureInputs, files, methods, reaches, platformRules, types);
    }
}
