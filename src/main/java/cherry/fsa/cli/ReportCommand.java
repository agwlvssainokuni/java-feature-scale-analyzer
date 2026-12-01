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
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.definition.PlatformRule;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import cherry.fsa.report.ReportModel;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import cherry.fsa.run.EntrypointDigest;
import cherry.fsa.run.IntermediateData;
import cherry.fsa.run.Run;
import cherry.fsa.run.RunStore;
import java.io.PrintWriter;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/**
 * サブコマンド {@code report}（E1、rules.md の BR6、FR4.9、functional-spec.md WF2）。保存済みの中間データだけから、按分の方式と基盤コード定義を変えて按分と出力をやり直す。
 *
 * <p>ソースは読まない。新しい実行 ID の実行のディレクトリに、中間データの写しと結果を書く。エントリポイント定義を渡したときは、中間データの digest と比べ、違えば analyze
 * の再実行を求める（終了コード 1）。指定しなかった設定は、元の実行の値を使う（BR6.3）。
 */
@Command(
        name = "report",
        mixinStandardHelpOptions = true,
        versionProvider = ToolVersion.class,
        description = "保存済みの中間データから、按分と出力だけをやり直します（ソースは読み直しません）。")
public final class ReportCommand implements Callable<Integer> {

    private static final Logger LOG = LoggerFactory.getLogger(ReportCommand.class);

    /** picocli が組み立てのときに入れる（call より前に必ず入る）。 */
    @Spec
    private @Nullable CommandSpec spec;

    // オプションのフィールドは、指定されなければ null のまま（--run-dir は picocli の必須なので call の前に必ず入る）

    @Option(
            names = "--run-dir",
            required = true,
            paramLabel = "<path>",
            description = "元の実行のディレクトリ（analyze が作った <出力先>/<実行ID>。必須）")
    private @Nullable String runDir;

    @Option(names = "--entrypoints", paramLabel = "<path>", description = "エントリポイント定義（渡すときは、解析したときの定義と中身が同じであること）")
    private @Nullable String entrypoints;

    @Option(names = "--platform", paramLabel = "<path>", description = "基盤コード定義（既定：元の実行で使ったもの）")
    private @Nullable String platform;

    @Option(names = "--config", paramLabel = "<path>", description = "設定ファイル（YAML / JSON）。引数が優先する")
    private @Nullable String config;

    @Option(names = "--output-dir", paramLabel = "<path>", description = "出力先（既定：--run-dir の親のディレクトリ）")
    private @Nullable String outputDir;

    @Option(names = "--format", paramLabel = "<formats>", description = "出力の形式。jsonl・json・csv・md のカンマ区切り（既定：元の実行の値）")
    private @Nullable String format;

    @Option(names = "--allocation", paramLabel = "<mode>", description = "按分方式。EQUAL_REACH か CALL_COUNT（既定：元の実行の値）")
    private @Nullable String allocation;

    @Option(names = "--ruleset-version", paramLabel = "<version>", description = "ルールのバージョン（既定：元の実行の値）")
    private @Nullable String rulesetVersion;

    @Option(names = "--lang", paramLabel = "<lang>", description = "レポートとターミナル表示の言語。ja か en（既定：元の実行の値）")
    private @Nullable String lang;

    @Option(names = "--verbose", description = "詳しいログを標準エラーに出す")
    private boolean verbose;

    private final DefinitionLoader definitionLoader;
    private final RunStore runStore;
    private final AllocationEngine allocationEngine;
    private final ReportWriter reportWriter;
    private final Messages messages;
    private final VerboseLogging verboseLogging;

    /**
     * 部品を受け取って作る（部品はインターフェースだけで受け取る。NFR8.4）。
     *
     * @param definitionLoader 定義の読み込み
     * @param runStore 実行と中間データ
     * @param allocationEngine 按分
     * @param reportWriter 出力
     * @param messages 文言
     * @param verboseLogging 詳しいログの切り替え
     */
    public ReportCommand(
            DefinitionLoader definitionLoader,
            RunStore runStore,
            AllocationEngine allocationEngine,
            ReportWriter reportWriter,
            Messages messages,
            VerboseLogging verboseLogging) {
        this.definitionLoader = Objects.requireNonNull(definitionLoader);
        this.runStore = Objects.requireNonNull(runStore);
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
        Path workingDirectory = Path.of("").toAbsolutePath();

        // WF2 1：引数と設定ファイルの値を決める（元の実行の値で埋めるのは中間データを読んだ後）
        EffectiveSettings requested = SettingsResolver.resolve(
                        EffectiveSettings.Command.REPORT, arguments(), workingDirectory)
                .settings();
        Path runDirectory = runDirectory(workingDirectory);

        // WF2 2：中間データを読み、確かめる（schemaVersion・値。BR6.1）
        IntermediateData source = runStore.readIntermediate(runDirectory);

        // 渡されたエントリポイント定義と基盤コード定義を読む（2つの誤りを合わせて数える。BR6.1）
        Definitions definitions = loadDefinitions(requested);
        if (definitions.features() != null) {
            String digest = EntrypointDigest.digestOf(definitions.features());
            if (!digest.equals(source.entrypointDefinitionDigest())) {
                // BR6.2：到達解析（②）のやり直しが要るので、analyze の再実行を求める（出力は作らない）
                throw new FsaInputException(
                        requested.entrypointsPath(),
                        null,
                        "--entrypoints",
                        "エントリポイント定義が解析したときと違います。",
                        "analyze を実行し直してください（エントリポイント定義を変えたときは、到達解析からやり直す必要があります）。");
            }
        }
        EffectiveSettings settings = merge(requested, source.run().settings(), runDirectory);
        Language language = Language.of(settings.reportLanguage());
        SummaryPrinter printer = new SummaryPrinter(messages, language, out);
        LOG.debug("effective settings of report: {}", settings);

        // WF2 3：新しい実行のディレクトリを作り、中間データを写す（BR6.1・BR7.1）
        Run run = runStore.createRun(settings, source.run().runId());
        try {
            List<PlatformRuleInput> platformRules = definitions.platformRules() != null
                    ? definitions.platformRules().stream()
                            .map(PlatformRule::toInput)
                            .toList()
                    : source.allocationInput().platformRules();
            runStore.writeIntermediateFrom(run, source, platformRules);
            return allocateAndWrite(run, settings, source, platformRules, printer, language);
        } catch (RuntimeException e) {
            err.println(messages.text(
                    MessageKey.ERROR_RUN_DIRECTORY_KEPT,
                    language,
                    run.runDirectory().toString()));
            err.flush();
            throw e;
        }
    }

    /** WF2 4：中間データから作った按分の入力で按分し、書く（analyze の WF1 3〜5 と同じ）。 */
    private int allocateAndWrite(
            Run run,
            EffectiveSettings settings,
            IntermediateData source,
            List<PlatformRuleInput> platformRules,
            SummaryPrinter printer,
            Language language) {
        AllocationInput original = source.allocationInput();
        AllocationInput input = new AllocationInput(
                run.runId(),
                settings.allocationMode(),
                original.features(),
                original.files(),
                original.methods(),
                original.reaches(),
                platformRules,
                original.typeAnnotations());
        AllocationResult result = allocationEngine.allocate(input);
        runStore.writeDiagnostics(run, result.diagnostics());
        List<Diagnostic> diagnostics = new ArrayList<>(source.diagnostics());
        diagnostics.addAll(result.diagnostics());

        Map<UnresolvedCall.Reason, Integer> counts = source.unresolvedCountsByReason();
        List<ReportModel.UnparsedFile> unparsed = new ArrayList<>();
        for (IntermediateData.UnparsedFile file : source.unparsedFiles()) {
            unparsed.add(new ReportModel.UnparsedFile(file.relativePath(), file.reason() == null ? "" : file.reason()));
        }
        ReportModel model = ReportModels.of(run, result, diagnostics, counts, source.unresolvedSamples(), unparsed);
        reportWriter.write(model, AnalyzeCommand.formats(settings), language, run.runDirectory());
        printer.allocated(result);
        long unresolved = counts.values().stream().mapToLong(Integer::longValue).sum();
        printer.summary(result, unresolved, unparsed.size(), run.runDirectory());
        runStore.writeDiagnostics(run, SummaryPrinter.fallbackDiagnostics(messages));
        return result.reconciliation().isOk() ? AnalyzeCommand.EXIT_OK : AnalyzeCommand.EXIT_RECONCILIATION_NG;
    }

    /**
     * 引数・設定ファイルで決まらなかった値を、元の実行の値で埋める（BR6.3）。解析の範囲に関わる設定は元の実行の値をそのまま写す。
     *
     * @param requested 引数と設定ファイルから決めた設定
     * @param original 元の実行の設定
     * @param runDirectory 元の実行のディレクトリ
     * @return この実行の設定
     */
    static EffectiveSettings merge(EffectiveSettings requested, EffectiveSettings original, Path runDirectory) {
        Map<String, ValueSource> sources = new TreeMap<>(requested.sourceOfEachValue());
        boolean allocationGiven = given(sources, "allocation");
        boolean versionGiven = given(sources, "rulesetVersion");
        boolean langGiven = given(sources, "lang");
        boolean formatGiven = given(sources, "format");
        boolean platformGiven = given(sources, "platform");
        boolean entrypointsGiven = given(sources, "entrypoints");
        boolean outputGiven = given(sources, "outputDir");
        for (String key :
                List.of("allocation", "rulesetVersion", "lang", "format", "platform", "entrypoints", "outputDir")) {
            if (!given(sources, key)) {
                sources.put(key, ValueSource.SOURCE_RUN);
            }
        }
        for (String key : List.of("projectRoot", "includeTests", "modules", "excludeModules", "exclude", "classpath")) {
            sources.put(key, ValueSource.SOURCE_RUN);
        }
        // 出力先の既定は、元の実行のディレクトリがある出力先（run.json の中のパスは開くのに使わない。NFR10.10）
        Path parent = runDirectory.getParent();
        Path outputDir = outputGiven ? requested.outputDir() : (parent == null ? runDirectory : parent);
        return new EffectiveSettings(
                EffectiveSettings.Command.REPORT,
                original.projectRoot(),
                entrypointsGiven ? requested.entrypointsPath() : original.entrypointsPath(),
                outputDir,
                allocationGiven ? requested.allocationMode() : original.allocationMode(),
                versionGiven ? requested.rulesetVersion() : original.rulesetVersion(),
                langGiven ? requested.reportLanguage() : original.reportLanguage(),
                sources,
                platformGiven ? requested.platformPath() : original.platformPath(),
                requested.configPath(),
                formatGiven ? requested.formats() : original.formats(),
                original.includeTests(),
                original.modules(),
                original.excludeModules(),
                original.exclude(),
                original.classpath());
    }

    private static boolean given(Map<String, ValueSource> sources, String key) {
        ValueSource source = sources.get(key);
        return source == ValueSource.ARGUMENT || source == ValueSource.CONFIG;
    }

    /**
     * 渡されたエントリポイント定義と基盤コード定義（渡されなければ null）。
     *
     * @param features エントリポイント定義
     * @param platformRules 基盤コード定義
     */
    private record Definitions(
            @Nullable List<FeatureDefinition> features,
            @Nullable List<PlatformRule> platformRules) {}

    private Definitions loadDefinitions(EffectiveSettings settings) {
        List<FsaInputException> errors = new ArrayList<>();
        List<FeatureDefinition> features = null;
        List<PlatformRule> rules = null;
        if (settings.entrypointsPath() != null) {
            try {
                features = definitionLoader.loadEntrypoints(settings.entrypointsPath());
            } catch (FsaInputException e) {
                errors.add(e);
            }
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

    private Path runDirectory(Path workingDirectory) {
        // --run-dir は picocli の必須のオプションなので、call の前に必ず入っている
        String runDir = Objects.requireNonNull(this.runDir);
        try {
            if (runDir.isEmpty()) {
                throw new InvalidPathException(runDir, "empty");
            }
            return workingDirectory.resolve(runDir).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new FsaInputException(
                    null,
                    null,
                    "--run-dir",
                    "--run-dir のパス「" + DisplayText.quote(runDir) + "」が正しくありません。",
                    "analyze で作った実行のディレクトリを指定してください。");
        }
    }

    /** 引数で指定された値（E4 のキーと config）。指定されなかったものは入れない。 */
    private Map<String, Object> arguments() {
        Map<String, Object> values = new HashMap<>();
        putIfPresent(values, "entrypoints", entrypoints);
        putIfPresent(values, "platform", platform);
        putIfPresent(values, "config", config);
        putIfPresent(values, "outputDir", outputDir);
        putIfPresent(values, "format", format);
        putIfPresent(values, "allocation", allocation);
        putIfPresent(values, "rulesetVersion", rulesetVersion);
        putIfPresent(values, "lang", lang);
        return values;
    }

    private static void putIfPresent(Map<String, Object> values, String key, @Nullable Object value) {
        if (value != null) {
            values.put(key, value);
        }
    }
}
