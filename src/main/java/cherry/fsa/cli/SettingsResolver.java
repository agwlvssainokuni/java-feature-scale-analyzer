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

import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.Glob;
import cherry.fsa.core.InputProblem;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.EffectiveSettings.Command;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import java.io.File;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 引数・設定ファイル・既定値から、実際に使う設定を決める（BR5.1〜BR5.5、FR1.4。analyze・report・suggest-entrypoints で共通）。
 *
 * <p>キーごとに「引数 &gt; 設定ファイル &gt; 既定値」で決め、出どころを記録する。並びの値は、引数で指定すれば設定ファイルの値をまるごと置き換える。設定ファイルの中のパスは設定ファイルのある場所から、引数のパスは作業ディレクトリから解く。引数と設定ファイルの誤りは、まとめて最大
 * 20 件の入力の誤りにする（WF1 の 3）。
 */
final class SettingsResolver {

    private static final Pattern RULESET_VERSION = Pattern.compile("[A-Za-z0-9._-]{1,32}");
    private static final Set<String> FORMATS = Set.of("jsonl", "json", "csv", "md");
    private static final Set<String> LANGUAGES = Set.of("ja", "en");

    /** 既定の出力先。 */
    static final String DEFAULT_OUTPUT_DIR = "./fsa-out";

    /**
     * 決めた設定。
     *
     * @param settings 実際に使う設定
     * @param diagnostics 設定を決めるときの警告（依存 JAR のディレクトリ）
     */
    record Result(EffectiveSettings settings, List<Diagnostic> diagnostics) {
        Result {
            Objects.requireNonNull(settings, "settings");
            diagnostics = List.copyOf(diagnostics);
        }
    }

    private final Command command;
    private final Map<String, Object> arguments;
    private final Path workingDirectory;
    private final List<InputProblem> configProblems = new ArrayList<>();
    private final List<InputProblem> problems = new ArrayList<>();
    private final Map<String, ValueSource> sources = new TreeMap<>();
    /** 設定ファイル（--config が指定されて読めたときだけ。ほかは null）。 */
    private ConfigFileReader.@Nullable Config config;

    private SettingsResolver(Command command, Map<String, Object> arguments, Path workingDirectory) {
        this.command = command;
        this.arguments = Map.copyOf(arguments);
        this.workingDirectory = workingDirectory;
    }

    /**
     * 設定を決める。
     *
     * @param command サブコマンド
     * @param arguments 引数で指定された値（キーは E4 のキーと {@code config}。値は {@link String}・{@link Boolean}・{@code List<String>}）
     * @param workingDirectory 作業ディレクトリ（絶対パス）
     * @return 決めた設定と警告
     * @throws FsaInputException 引数か設定ファイルに誤りがある、必須の値がないとき
     */
    static Result resolve(Command command, Map<String, Object> arguments, Path workingDirectory) {
        return new SettingsResolver(command, arguments, workingDirectory).resolve();
    }

    private Result resolve() {
        Path configPath = null;
        if (arguments.get("config") instanceof String text) {
            configPath = argumentPath("config", text);
            if (configPath != null) {
                try {
                    config = ConfigFileReader.read(configPath);
                    configProblems.addAll(config.problems());
                } catch (FsaInputException e) {
                    configProblems.addAll(e.problems());
                }
            }
        }
        sources.put("config", configPath == null ? ValueSource.DEFAULT : ValueSource.ARGUMENT);

        Path projectRoot = path("projectRoot");
        Path entrypoints = path("entrypoints");
        Path platform = path("platform");
        Path outputDir = path("outputDir");
        if (outputDir == null) {
            outputDir = workingDirectory.resolve(DEFAULT_OUTPUT_DIR).normalize();
        }
        Set<String> formats = formats();
        AllocationMode allocation = allocation();
        String rulesetVersion = rulesetVersion();
        String lang = lang();
        boolean includeTests = includeTests();
        List<String> modules = strings("modules");
        List<String> excludeModules = strings("excludeModules");
        List<String> exclude = excludes();
        ClasspathExpander.Result classpath = ClasspathExpander.expand(classpathEntries());
        problems.addAll(classpath.problems());
        requireForCommand(projectRoot, entrypoints);

        List<InputProblem> all = new ArrayList<>(configProblems);
        all.addAll(problems);
        if (!all.isEmpty()) {
            throw FsaInputException.of(all);
        }
        EffectiveSettings settings = new EffectiveSettings(
                command,
                projectRoot,
                entrypoints,
                outputDir,
                allocation,
                rulesetVersion,
                lang,
                sources,
                platform,
                configPath,
                formats,
                includeTests,
                modules,
                excludeModules,
                exclude,
                classpath.jars());
        return new Result(settings, classpath.diagnostics());
    }

    // ---- 値の出どころを選ぶ ----

    /** 引数の値（なければ null）。 */
    private @Nullable Object argument(String key) {
        return arguments.get(key);
    }

    /** 設定ファイルの値（なければ null）。 */
    private ConfigFileReader.@Nullable ConfigValue configValue(String key) {
        return config == null ? null : config.values().get(key);
    }

    private static String option(String key) {
        StringBuilder sb = new StringBuilder("--");
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            if (Character.isUpperCase(c)) {
                sb.append('-').append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        String name = sb.toString();
        return switch (key) {
            case "modules" -> "--module";
            case "excludeModules" -> "--exclude-module";
            default -> name;
        };
    }

    private void argumentProblem(String key, String reason, String fix) {
        problems.add(new InputProblem(null, null, option(key), reason, fix));
    }

    /** 設定ファイルの値の誤り（値は設定ファイルから取ったものなので、config は必ずある）。 */
    private void configProblem(String key, ConfigFileReader.ConfigValue value, String reason, String fix) {
        problems.add(new InputProblem(Objects.requireNonNull(config).file(), value.line(), key, reason, fix));
    }

    // ---- キーごとの値 ----

    private @Nullable Path path(String key) {
        if (argument(key) instanceof String text) {
            sources.put(key, ValueSource.ARGUMENT);
            return argumentPath(key, text);
        }
        ConfigFileReader.ConfigValue value = configValue(key);
        if (value != null) {
            sources.put(key, ValueSource.CONFIG);
            return configPath(key, value, (String) value.value());
        }
        sources.put(key, ValueSource.DEFAULT);
        return null;
    }

    private @Nullable Path argumentPath(String key, String text) {
        try {
            if (text.isEmpty()) {
                throw new InvalidPathException(text, "empty");
            }
            return workingDirectory.resolve(text).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            argumentProblem(key, option(key) + " のパス「" + DisplayText.quote(text) + "」が正しくありません。", "正しいパスを指定してください。");
            return null;
        }
    }

    private @Nullable Path configPath(String key, ConfigFileReader.ConfigValue value, String text) {
        try {
            if (text.isEmpty()) {
                throw new InvalidPathException(text, "empty");
            }
            return configDirectory().resolve(text).toAbsolutePath().normalize();
        } catch (InvalidPathException e) {
            configProblem(
                    key,
                    value,
                    key + " のパス「" + DisplayText.quote(text) + "」が正しくありません。",
                    "正しいパスを書いてください（設定ファイルのある場所からの相対で解きます）。");
            return null;
        }
    }

    /** 設定ファイルのある場所（設定ファイルの値を解くときだけ呼ぶので、config は必ずある）。 */
    private Path configDirectory() {
        Path parent = Objects.requireNonNull(config).file().getParent();
        return parent == null ? workingDirectory : parent;
    }

    private Set<String> formats() {
        List<String> values;
        ConfigFileReader.ConfigValue fromConfig = null;
        if (argument("format") instanceof String text) {
            sources.put("format", ValueSource.ARGUMENT);
            values = List.of(text.split(",", -1));
        } else if (configValue("format") != null) {
            sources.put("format", ValueSource.CONFIG);
            fromConfig = configValue("format");
            values = stringList(fromConfig);
        } else {
            sources.put("format", ValueSource.DEFAULT);
            return EffectiveSettings.DEFAULT_FORMATS;
        }
        Set<String> formats = new LinkedHashSet<>();
        for (String value : values) {
            String format = value.strip();
            if (!FORMATS.contains(format)) {
                report(
                        "format",
                        fromConfig,
                        "出力の形式「" + DisplayText.quote(format) + "」は使えません。",
                        "jsonl・json・csv・md の1つ以上を指定してください（引数はカンマ区切り、設定ファイルは並び）。");
            } else {
                formats.add(format);
            }
        }
        if (values.isEmpty()) {
            report("format", fromConfig, "出力の形式が空です。", "jsonl・json・csv・md の1つ以上を指定してください。");
        }
        return formats.isEmpty() ? EffectiveSettings.DEFAULT_FORMATS : formats;
    }

    private AllocationMode allocation() {
        String text = scalar("allocation");
        if (text == null) {
            return AllocationMode.EQUAL_REACH;
        }
        for (AllocationMode mode : AllocationMode.values()) {
            if (mode.name().equals(text)) {
                return mode;
            }
        }
        report(
                "allocation",
                configValueIfUsed("allocation"),
                "按分方式「" + DisplayText.quote(text) + "」は使えません。",
                "EQUAL_REACH か CALL_COUNT を指定してください。");
        return AllocationMode.EQUAL_REACH;
    }

    private String rulesetVersion() {
        String text = scalar("rulesetVersion");
        if (text == null) {
            return "1.0";
        }
        if (!RULESET_VERSION.matcher(text).matches()) {
            report(
                    "rulesetVersion",
                    configValueIfUsed("rulesetVersion"),
                    "ルールのバージョン「" + DisplayText.quote(text) + "」の形が正しくありません。",
                    "英数字・.・-・_ の1〜32文字で指定してください（例：1.0）。");
            return "1.0";
        }
        return text;
    }

    private String lang() {
        String text = scalar("lang");
        if (text == null) {
            return "ja";
        }
        if (!LANGUAGES.contains(text)) {
            report(
                    "lang",
                    configValueIfUsed("lang"),
                    "言語「" + DisplayText.quote(text) + "」は使えません。",
                    "ja か en を指定してください。");
            return "ja";
        }
        return text;
    }

    /** 文字列の値を選ぶ（引数 &gt; 設定ファイル &gt; 既定値）。既定値なら null。 */
    private @Nullable String scalar(String key) {
        if (argument(key) instanceof String text) {
            sources.put(key, ValueSource.ARGUMENT);
            return text;
        }
        ConfigFileReader.ConfigValue value = configValue(key);
        if (value != null) {
            sources.put(key, ValueSource.CONFIG);
            return (String) value.value();
        }
        sources.put(key, ValueSource.DEFAULT);
        return null;
    }

    private ConfigFileReader.@Nullable ConfigValue configValueIfUsed(String key) {
        return sources.get(key) == ValueSource.CONFIG ? configValue(key) : null;
    }

    private void report(String key, ConfigFileReader.@Nullable ConfigValue fromConfig, String reason, String fix) {
        if (fromConfig != null) {
            configProblem(key, fromConfig, reason, fix);
        } else {
            argumentProblem(key, reason, fix);
        }
    }

    private boolean includeTests() {
        if (Boolean.TRUE.equals(argument("includeTests"))) {
            sources.put("includeTests", ValueSource.ARGUMENT);
            return true;
        }
        ConfigFileReader.ConfigValue value = configValue("includeTests");
        if (value != null) {
            sources.put("includeTests", ValueSource.CONFIG);
            return (Boolean) value.value();
        }
        sources.put("includeTests", ValueSource.DEFAULT);
        return false;
    }

    private List<String> strings(String key) {
        if (argument(key) instanceof List<?> list) {
            sources.put(key, ValueSource.ARGUMENT);
            return list.stream().map(String::valueOf).toList();
        }
        ConfigFileReader.ConfigValue value = configValue(key);
        if (value != null) {
            sources.put(key, ValueSource.CONFIG);
            return stringList(value);
        }
        sources.put(key, ValueSource.DEFAULT);
        return List.of();
    }

    private List<String> excludes() {
        List<String> patterns = strings("exclude");
        ConfigFileReader.ConfigValue fromConfig = configValueIfUsed("exclude");
        for (String pattern : patterns) {
            try {
                Glob.compile(pattern);
            } catch (IllegalArgumentException e) {
                report(
                        "exclude",
                        fromConfig,
                        "除外のパターン「" + DisplayText.quote(pattern) + "」の書き方が正しくありません。",
                        "対象ルートからの相対パスを / 区切りで書き、使えるのは **・*・? だけです（例：**/generated/**）。");
            }
        }
        return patterns;
    }

    private List<ClasspathExpander.Entry> classpathEntries() {
        List<ClasspathExpander.Entry> entries = new ArrayList<>();
        if (argument("classpath") instanceof List<?> list) {
            sources.put("classpath", ValueSource.ARGUMENT);
            for (Object item : list) {
                for (String text : String.valueOf(item).split(Pattern.quote(File.pathSeparator), -1)) {
                    if (text.isEmpty()) {
                        continue;
                    }
                    Path path = argumentPath("classpath", text);
                    if (path != null) {
                        entries.add(new ClasspathExpander.Entry(path, null, null, "--classpath"));
                    }
                }
            }
            return entries;
        }
        ConfigFileReader.ConfigValue value = configValue("classpath");
        if (value != null) {
            sources.put("classpath", ValueSource.CONFIG);
            for (String text : stringList(value)) {
                Path path = configPath("classpath", value, text);
                if (path != null) {
                    // 設定ファイルの値があるので、config は必ずある
                    entries.add(new ClasspathExpander.Entry(
                            path, Objects.requireNonNull(config).file(), value.line(), "classpath"));
                }
            }
            return entries;
        }
        sources.put("classpath", ValueSource.DEFAULT);
        return entries;
    }

    @SuppressWarnings("unchecked") // ConfigFileReader は LIST の型の値を List<String> で作る
    private static List<String> stringList(ConfigFileReader.ConfigValue value) {
        return (List<String>) value.value();
    }

    /** 決めた後で、コマンドの必須の値を確かめる（BR5.4）。 */
    private void requireForCommand(@Nullable Path projectRoot, @Nullable Path entrypoints) {
        if (command == Command.REPORT) {
            return;
        }
        if (projectRoot == null && sources.get("projectRoot") == ValueSource.DEFAULT) {
            problems.add(new InputProblem(
                    null,
                    null,
                    "--project-root",
                    "必須の引数がありません：--project-root（設定ファイルでは projectRoot）。",
                    "引数に --project-root <対象ルート> を付けるか、設定ファイルに projectRoot: <対象ルート> を書いてください。"));
        }
        if (command == Command.ANALYZE && entrypoints == null && sources.get("entrypoints") == ValueSource.DEFAULT) {
            problems.add(new InputProblem(
                    null,
                    null,
                    "--entrypoints",
                    "必須の引数がありません：--entrypoints（設定ファイルでは entrypoints）。",
                    "引数に --entrypoints <エントリポイント定義> を付けるか、設定ファイルに entrypoints: <エントリポイント定義> を書いてください。"));
        }
    }
}
