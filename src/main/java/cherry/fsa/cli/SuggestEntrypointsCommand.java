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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanRequest;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.suggest.EntrypointCandidate;
import cherry.fsa.suggest.EntrypointSuggester;
import cherry.fsa.suggest.TriggerKind;
import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

/**
 * サブコマンド {@code suggest-entrypoints}（E1、BR4.1、FR6.1）。設定を決め、対象ファイルを列挙して構造を解析し、候補を拾ってひな形を書く。
 *
 * <p>流れは ProjectScanner → LineClassifier → StructureAnalyzer → EntrypointSuggester で、到達解析と按分は動かさない。出力先の確かめは解析の前に行う（WF1 の 2）。
 */
@Command(
        name = "suggest-entrypoints",
        mixinStandardHelpOptions = true,
        versionProvider = ToolVersion.class,
        description = "アノテーションからエントリポイントの候補を拾い、エントリポイント定義のひな形（YAML）を出力します。")
public final class SuggestEntrypointsCommand implements Callable<Integer> {

    /** 既定の出力先（E1）。 */
    static final String DEFAULT_OUTPUT = "./entrypoints.yaml";

    private static final String OUTPUT_OPTION = "--output";

    /** picocli が組み立てのときに入れる（call より前に必ず入る）。 */
    @Spec
    private @Nullable CommandSpec spec;

    // 値は文字列で受け取り、SettingsResolver が analyze と同じ決まりで確かめる（BR5.3）。
    // オプションのフィールドは、指定されなければ null のまま（arguments() が指定されたものだけを渡す）

    @Option(
            names = "--project-root",
            paramLabel = "<path>",
            description = "解析するプロジェクトのルート（必須。設定ファイルの projectRoot でもよい）")
    private @Nullable String projectRoot;

    @Option(names = "--output", paramLabel = "<path>", description = "ひな形の出力先（既定：./entrypoints.yaml）。既にあれば上書きしない")
    private @Nullable String output;

    @Option(names = "--config", paramLabel = "<path>", description = "設定ファイル（YAML / JSON）。引数が優先する")
    private @Nullable String config;

    @Option(names = "--lang", paramLabel = "<lang>", description = "ターミナル表示の言語。ja か en（既定：ja）")
    private @Nullable String lang;

    @Option(names = "--include-tests", description = "テストコード（src/test など）も対象にする")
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

    private final ProjectScanner projectScanner;
    private final LineClassifier lineClassifier;
    private final StructureAnalyzer structureAnalyzer;
    private final EntrypointSuggester entrypointSuggester;
    private final Messages messages;

    /**
     * 部品を受け取って作る（部品はインターフェースだけで受け取る。NFR8.4）。
     *
     * @param projectScanner 対象ファイルの列挙
     * @param lineClassifier 行の分類
     * @param structureAnalyzer 構造の解析
     * @param entrypointSuggester 候補の抽出とひな形の出力
     * @param messages 文言
     */
    public SuggestEntrypointsCommand(
            ProjectScanner projectScanner,
            LineClassifier lineClassifier,
            StructureAnalyzer structureAnalyzer,
            EntrypointSuggester entrypointSuggester,
            Messages messages) {
        this.projectScanner = Objects.requireNonNull(projectScanner);
        this.lineClassifier = Objects.requireNonNull(lineClassifier);
        this.structureAnalyzer = Objects.requireNonNull(structureAnalyzer);
        this.entrypointSuggester = Objects.requireNonNull(entrypointSuggester);
        this.messages = Objects.requireNonNull(messages);
    }

    @Override
    public Integer call() {
        PrintWriter out = Objects.requireNonNull(spec).commandLine().getOut();
        Path workingDirectory = Path.of("").toAbsolutePath();

        // WF1 1：設定を決める（SettingsResolver。誤りは最大 20 件を FsaCommandLine が表示して終了コード 1）
        EffectiveSettings settings = SettingsResolver.resolve(
                        EffectiveSettings.Command.SUGGEST_ENTRYPOINTS, arguments(), workingDirectory)
                .settings();
        // 表示は --lang に従う（BR9.1）
        Language language = Language.of(settings.reportLanguage());

        // WF1 2：出力先を解析の前に確かめる（BR3.2。書くときにも上書きしない書き方で改めて確かめる）
        Path outputPath = outputPath(workingDirectory);
        checkOutput(outputPath);

        // WF1 3：モジュールを検出し、ファイルを列挙する
        // suggest-entrypoints では、SettingsResolver が対象ルートがなければ入力の誤りにする
        ScanResult scan = projectScanner.scan(new ScanRequest(
                Objects.requireNonNull(settings.projectRoot()),
                settings.modules(),
                settings.excludeModules(),
                settings.exclude(),
                settings.includeTests()));

        // WF1 4：行を分類し、構造を解析する（構文解析は専用のスレッドの上）
        Map<String, FileLineProfile> profiles = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            profiles.put(file.relativePath(), AnalyzeCommand.classify(lineClassifier, file));
        }
        StructureResult structure = structureAnalyzer.analyze(scan.sourceFiles(), profiles, Set.of());
        out.println(messages.text(
                MessageKey.SUGGEST_PROGRESS_STRUCTURE,
                language,
                structure.files().size(),
                structure.methods().size()));
        out.flush();

        // WF1 5・6：候補を拾い、ひな形を書く（候補がなければ空のひな形。BR3.3）
        List<EntrypointCandidate> candidates = entrypointSuggester.suggest(structure);
        entrypointSuggester.writeTemplate(candidates, outputPath);

        // WF1 7：要約
        if (candidates.isEmpty()) {
            out.println(messages.text(MessageKey.SUGGEST_NO_CANDIDATES, language));
        } else {
            Map<TriggerKind, Integer> counts = new EnumMap<>(TriggerKind.class);
            for (TriggerKind kind : TriggerKind.values()) {
                counts.put(kind, 0);
            }
            for (EntrypointCandidate candidate : candidates) {
                counts.merge(candidate.triggerKind(), 1, Integer::sum);
            }
            out.println(messages.text(
                    MessageKey.SUGGEST_CANDIDATES,
                    language,
                    counts.get(TriggerKind.REQUEST_MAPPING),
                    counts.get(TriggerKind.EVENT_LISTENER),
                    counts.get(TriggerKind.SCHEDULED),
                    counts.get(TriggerKind.RUNNER),
                    candidates.size()));
        }
        long unparsed = structure.files().stream()
                .filter(f -> f.parseStatus() == ParseStatus.UNPARSED)
                .count();
        if (unparsed > 0) {
            out.println(messages.text(MessageKey.SUGGEST_UNPARSED, language, unparsed));
        }
        out.println(messages.text(MessageKey.SUGGEST_WROTE, language, displayPath(outputPath)));
        out.flush();
        return AnalyzeCommand.EXIT_OK;
    }

    /** {@code --output} を作業ディレクトリから解く（既定は {@value #DEFAULT_OUTPUT}）。 */
    private Path outputPath(Path workingDirectory) {
        String text = output == null ? DEFAULT_OUTPUT : output;
        try {
            if (text.isEmpty()) {
                throw new InvalidPathException(text, "empty");
            }
            return workingDirectory.resolve(text).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            throw new FsaInputException(
                    null,
                    null,
                    OUTPUT_OPTION,
                    "--output のパス「" + DisplayText.quote(text) + "」が正しくありません。",
                    "正しいパスを指定してください。");
        }
    }

    /** 出力先が既にある（記号リンクを含む）か、親のディレクトリがなければ入力の誤り（BR3.2）。 */
    private static void checkOutput(Path outputPath) {
        if (Files.exists(outputPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new FsaInputException(
                    outputPath,
                    null,
                    OUTPUT_OPTION,
                    "出力先にファイルが既にあります（上書きしません）。",
                    "別の --output を指定するか、既存のファイルを消してください。");
        }
        Path parent = outputPath.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new FsaInputException(
                    outputPath, null, OUTPUT_OPTION, "出力先のディレクトリがありません。", "既にあるディレクトリの中のパスを --output に指定してください。");
        }
    }

    /** 表示ではパスの区切りを {@code /} にそろえる（NFR4）。 */
    private static String displayPath(Path path) {
        return DisplayText.quote(path.toString().replace(File.separatorChar, '/'));
    }

    /** 引数で指定された値（E4 のキーと config）。指定されなかったものは入れない。 */
    private Map<String, Object> arguments() {
        Map<String, Object> values = new HashMap<>();
        putIfPresent(values, "projectRoot", projectRoot);
        putIfPresent(values, "config", config);
        putIfPresent(values, "lang", lang);
        if (includeTests) {
            values.put("includeTests", true);
        }
        putIfPresent(values, "modules", modules);
        putIfPresent(values, "excludeModules", excludeModules);
        putIfPresent(values, "exclude", exclude);
        return values;
    }

    private static void putIfPresent(Map<String, Object> values, String key, @Nullable Object value) {
        if (value != null) {
            values.put(key, value);
        }
    }
}
