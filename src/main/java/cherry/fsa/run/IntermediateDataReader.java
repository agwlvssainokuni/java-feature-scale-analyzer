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
package cherry.fsa.run;

import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaSchemaMismatchException;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.run.EffectiveSettings.Command;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import cherry.fsa.run.IntermediateRecordReader.FieldType;
import cherry.fsa.run.IntermediateRecordReader.Nested;
import cherry.fsa.run.IntermediateRecordReader.Problems;
import cherry.fsa.run.IntermediateRecordReader.RecordException;
import cherry.fsa.run.IntermediateRecordReader.Simple;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * 元の実行の中間データを読み、確かめ、按分の入力を組み立てる（BR6.1、NFR10.9〜NFR10.11、E5 の reading）。
 *
 * <p>開くのは {@code --run-dir} の下の固定の名前のファイルだけで、中間データの中のパスは値として持つだけ（NFR10.10）。按分を始める前にすべての値を確かめ、誤りは最大 20 件を表示する。
 */
final class IntermediateDataReader {

    /** 読める中間データの形式の版の、大きい方の番号。 */
    static final String SUPPORTED_MAJOR = "1";

    static final Map<String, FieldType> SETTINGS_FIELDS = settingsFields();

    static final Map<String, FieldType> RUN_JSON_FIELDS = runJsonFields();

    private static Map<String, FieldType> settingsFields() {
        Map<String, FieldType> map = new LinkedHashMap<>();
        map.put("command", Simple.STRING);
        map.put("projectRoot", Simple.NULLABLE_STRING);
        map.put("entrypoints", Simple.NULLABLE_STRING);
        map.put("platform", Simple.NULLABLE_STRING);
        map.put("config", Simple.NULLABLE_STRING);
        map.put("outputDir", Simple.STRING);
        map.put("format", Simple.STRING_LIST);
        map.put("allocation", Simple.STRING);
        map.put("rulesetVersion", Simple.STRING);
        map.put("lang", Simple.STRING);
        map.put("includeTests", Simple.BOOLEAN);
        map.put("modules", Simple.STRING_LIST);
        map.put("excludeModules", Simple.STRING_LIST);
        map.put("exclude", Simple.STRING_LIST);
        map.put("classpath", Simple.STRING_LIST);
        map.put("sourceOfEachValue", Simple.STRING_MAP);
        return Map.copyOf(map);
    }

    private static Map<String, FieldType> runJsonFields() {
        Map<String, FieldType> map = new LinkedHashMap<>();
        map.put("schemaVersion", Simple.STRING);
        map.put("runId", Simple.STRING);
        map.put("rulesetVersion", Simple.STRING);
        map.put("toolVersion", Simple.STRING);
        map.put("startedAt", Simple.STRING);
        map.put("sourceRunId", Simple.NULLABLE_STRING);
        map.put("settings", new Nested(SETTINGS_FIELDS));
        map.put("entrypointDefinitionDigest", Simple.STRING);
        return Map.copyOf(map);
    }

    private IntermediateDataReader() {}

    /**
     * 中間データを読む。
     *
     * @param runDirectory 元の実行のディレクトリ（--run-dir）
     * @return 中間データ
     */
    static IntermediateData read(Path runDirectory) {
        Path directory = runDirectory.toAbsolutePath().normalize();
        if (!Files.isDirectory(directory)) {
            throw new FsaInputException(
                    directory, null, "--run-dir", "実行のディレクトリがありません。", "analyze で作った実行のディレクトリを --run-dir に指定してください。");
        }
        Path intermediate = directory.resolve(IntermediateRecordWriter.DIRECTORY);
        Path runJson = intermediate.resolve(IntermediateRecordWriter.RUN_JSON);
        if (!Files.isRegularFile(runJson, LinkOption.NOFOLLOW_LINKS)) {
            throw new FsaInputException(
                    runJson,
                    null,
                    "--run-dir",
                    "intermediate/run.json がありません。中間データの書き出しが途中で止まった実行か、実行のディレクトリではありません。",
                    "analyze が最後まで終わった実行のディレクトリを --run-dir に指定してください。");
        }
        RunJson head = readRunJson(runJson, directory);

        Problems problems = new Problems();
        Reading reading = new Reading(intermediate, problems);
        reading.readAll();
        problems.throwIfAny();

        AllocationInput input = new AllocationInput(
                head.run().runId(),
                head.run().settings().allocationMode(),
                reading.features,
                reading.files,
                reading.methods,
                reading.reaches,
                reading.platformRules,
                reading.types);
        Map<UnresolvedCall.Reason, Integer> counts = new EnumMap<>(UnresolvedCall.Reason.class);
        counts.putAll(reading.unresolvedCounts);
        return new IntermediateData(
                head.run(),
                input,
                head.digest(),
                reading.diagnostics,
                reading.callSiteCount,
                counts,
                reading.unresolvedSamples,
                reading.unparsedFiles);
    }

    /**
     * run.json から読んだ実行と digest。
     *
     * @param run 元の実行
     * @param digest エントリポイント定義の digest
     */
    record RunJson(Run run, String digest) {}

    /** run.json を読む。schemaVersion の大きい方の番号が違えば、ほかの値より先に版の違いの誤りにする。 */
    static RunJson readRunJson(Path runJson, Path runDirectory) {
        Map<String, Object> values;
        try {
            values = IntermediateRecordReader.parseRunJson(runJson, RUN_JSON_FIELDS);
        } catch (RecordException e) {
            Problems problems = new Problems();
            // RecordException は必ず理由を持つ（コンストラクタの reason）
            problems.add(runJson, e.line(), e.item(), Objects.requireNonNull(e.getMessage()));
            problems.throwIfAny();
            throw e;
        }
        Object schemaVersion = values.get("schemaVersion");
        if (schemaVersion instanceof String version) {
            String major = version.contains(".") ? version.substring(0, version.indexOf('.')) : version;
            if (!major.equals(SUPPORTED_MAJOR)) {
                throw new FsaSchemaMismatchException(
                        runJson,
                        "中間データの形式の版（schemaVersion " + cherry.fsa.core.DisplayText.quote(version)
                                + "）を、このツール（読める版は 1.x）は読めません。",
                        "このツールの版で analyze を実行し直して、中間データを作り直してください。");
            }
        }
        Problems problems = new Problems();
        try {
            IntermediateRecords.required(values, "schemaVersion");
            String runId = IntermediateRecords.required(values, "runId");
            String rulesetVersion = IntermediateRecords.required(values, "rulesetVersion");
            String toolVersion = IntermediateRecords.required(values, "toolVersion");
            Instant startedAt = instant(IntermediateRecords.required(values, "startedAt"));
            String sourceRunId = (String) values.get("sourceRunId");
            String digest = IntermediateRecords.required(values, "entrypointDefinitionDigest");
            @SuppressWarnings("unchecked") // IntermediateRecordReader は Nested を Map<String, Object> で作る
            Map<String, Object> settings = (Map<String, Object>) values.get("settings");
            if (settings == null) {
                throw new RecordException("settings", "settings がありません。");
            }
            Run run = new Run(
                    runId, rulesetVersion, startedAt, toolVersion, runDirectory, sourceRunId, settings(settings));
            return new RunJson(run, digest);
        } catch (RecordException e) {
            problems.add(runJson, null, e.item(), Objects.requireNonNull(e.getMessage()));
            problems.throwIfAny();
            throw e;
        }
    }

    private static Instant instant(String text) {
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            throw new RecordException("startedAt", "startedAt「" + text + "」が日時の形ではありません。");
        }
    }

    @SuppressWarnings(
            "unchecked") // IntermediateRecordReader は STRING_LIST を List<String>、STRING_MAP を Map<String, String> で作る
    private static EffectiveSettings settings(Map<String, Object> v) {
        Command command = command(IntermediateRecords.required(v, "command"));
        AllocationMode allocation = IntermediateRecords.enumValue(AllocationMode.class, v, "allocation");
        String lang = IntermediateRecords.required(v, "lang");
        if (!lang.equals("ja") && !lang.equals("en")) {
            throw new RecordException("settings.lang", "settings.lang「" + lang + "」は ja でも en でもありません。");
        }
        List<String> format = (List<String>) list(v, "format");
        Set<String> formats = new LinkedHashSet<>();
        for (String f : format) {
            if (!Set.of("jsonl", "json", "csv", "md").contains(f)) {
                throw new RecordException("settings.format", "settings.format の値「" + f + "」は知らない形式です。");
            }
            formats.add(f);
        }
        if (formats.isEmpty()) {
            throw new RecordException("settings.format", "settings.format が空です。");
        }
        Object includeTests = v.get("includeTests");
        if (includeTests == null) {
            throw new RecordException("settings.includeTests", "settings.includeTests がありません。");
        }
        Map<String, ValueSource> sources = new TreeMap<>();
        Object sourceMap = v.get("sourceOfEachValue");
        if (sourceMap != null) {
            for (Map.Entry<String, String> entry : ((Map<String, String>) sourceMap).entrySet()) {
                sources.put(entry.getKey(), valueSource(entry.getKey(), entry.getValue()));
            }
        }
        List<Path> classpath = new ArrayList<>();
        for (String text : (List<String>) list(v, "classpath")) {
            classpath.add(path("classpath", text));
        }
        return new EffectiveSettings(
                command,
                nullablePath(v, "projectRoot"),
                nullablePath(v, "entrypoints"),
                path("outputDir", IntermediateRecords.required(v, "outputDir")),
                allocation,
                IntermediateRecords.required(v, "rulesetVersion"),
                lang,
                sources,
                nullablePath(v, "platform"),
                nullablePath(v, "config"),
                formats,
                (Boolean) includeTests,
                (List<String>) list(v, "modules"),
                (List<String>) list(v, "excludeModules"),
                (List<String>) list(v, "exclude"),
                classpath);
    }

    private static List<?> list(Map<String, Object> v, String name) {
        Object value = v.get(name);
        if (value == null) {
            throw new RecordException("settings." + name, "settings." + name + " がありません。");
        }
        return (List<?>) value;
    }

    private static Command command(String text) {
        for (Command command : Command.values()) {
            if (IntermediateRecordWriter.commandName(command).equals(text)) {
                return command;
            }
        }
        throw new RecordException("settings.command", "settings.command「" + text + "」は知らないサブコマンドです。");
    }

    private static ValueSource valueSource(String key, String text) {
        for (ValueSource source : ValueSource.values()) {
            if (IntermediateRecordWriter.sourceName(source).equals(text)) {
                return source;
            }
        }
        throw new RecordException(
                "settings.sourceOfEachValue." + key,
                "settings.sourceOfEachValue." + key + " の値「" + text + "」は知らない値です。");
    }

    private static @Nullable Path nullablePath(Map<String, Object> v, String name) {
        Object value = v.get(name);
        return value == null ? null : path(name, (String) value);
    }

    /** パスの文字列を値として持つ（このパスでファイルを開かない。NFR10.10）。 */
    private static Path path(String name, String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            throw new RecordException("settings." + name, "settings." + name + " がパスの形ではありません。");
        }
    }

    /** 各 jsonl を読んで確かめる作業場所。 */
    private static final class Reading {
        private final Path directory;
        private final Problems problems;

        final List<AllocationInput.FeatureInput> features = new ArrayList<>();
        final List<PlatformRuleInput> platformRules = new ArrayList<>();
        final List<AllocationInput.FileInput> files = new ArrayList<>();
        final List<AllocationInput.TypeAnnotationInput> types = new ArrayList<>();
        final List<AllocationInput.MethodInput> methods = new ArrayList<>();
        final List<AllocationInput.ReachInput> reaches = new ArrayList<>();
        final List<Diagnostic> diagnostics = new ArrayList<>();
        final Map<UnresolvedCall.Reason, Integer> unresolvedCounts = new TreeMap<>();
        final List<UnresolvedCall> unresolvedSamples = new ArrayList<>();
        final List<IntermediateData.UnparsedFile> unparsedFiles = new ArrayList<>();
        int callSiteCount;

        private final Set<String> featureIds = new HashSet<>();
        private final Set<String> ruleIds = new HashSet<>();
        private final Set<String> filePaths = new HashSet<>();
        private final Set<MethodSignature> signatures = new TreeSet<>();
        private final Set<String> reachKeys = new HashSet<>();

        /** files.jsonl で誤りにした行の relativePath（そのファイルのメソッドの誤りを連鎖して出さないため）。 */
        private final Set<String> rejectedFilePaths = new HashSet<>();

        /** files.jsonl の各ファイルの行番号と inMethod（メソッドの inMethod の和と比べるため）。 */
        private final Map<String, FileInMethod> fileInMethods = new LinkedHashMap<>();

        /** methods.jsonl のメソッドの inMethod の、ファイルごとの和。 */
        private final Map<String, LineCounts> methodInMethodSums = new HashMap<>();

        Reading(Path directory, Problems problems) {
            this.directory = directory;
            this.problems = problems;
        }

        private Path file(String name) {
            return directory.resolve(name);
        }

        void readAll() {
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.FEATURES),
                    IntermediateRecords.FEATURE_FIELDS,
                    problems,
                    IntermediateRecords::feature,
                    (r, line) -> {
                        if (!featureIds.add(r.featureId())) {
                            throw new RecordException("featureId", "featureId「" + r.featureId() + "」が重なっています。");
                        }
                        features.add(new AllocationInput.FeatureInput(r.featureId(), r.description()));
                    });
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.PLATFORM_RULES),
                    IntermediateRecords.PLATFORM_RULE_FIELDS,
                    problems,
                    IntermediateRecords::platformRule,
                    (r, line) -> {
                        if (!ruleIds.add(r.rule().ruleId())) {
                            throw new RecordException(
                                    "ruleId", "ruleId「" + r.rule().ruleId() + "」が重なっています。");
                        }
                        platformRules.add(r.rule());
                    });
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.FILES),
                    IntermediateRecords.FILE_FIELDS,
                    problems,
                    values -> rememberPathOnFailure(values, rejectedFilePaths, IntermediateRecords::file),
                    (r, line) -> {
                        if (!filePaths.add(r.relativePath())) {
                            throw new RecordException("relativePath", "relativePath が重なっています。");
                        }
                        fileInMethods.put(r.relativePath(), new FileInMethod(line, r.inMethod()));
                        files.add(new AllocationInput.FileInput(
                                r.relativePath(), r.parseStatus(), r.totals(), r.outsideMethod(), r.unattributed()));
                        if (r.parseStatus() == ParseStatus.UNPARSED) {
                            unparsedFiles.add(
                                    new IntermediateData.UnparsedFile(r.relativePath(), r.parseFailureReason()));
                        }
                    });
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.TYPES),
                    IntermediateRecords.TYPE_FIELDS,
                    problems,
                    IntermediateRecords::type,
                    (r, line) -> types.add(
                            new AllocationInput.TypeAnnotationInput(r.fqcn(), r.relativePath(), r.annotations())));
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.METHODS),
                    IntermediateRecords.METHOD_FIELDS,
                    problems,
                    IntermediateRecords::method,
                    (r, line) -> {
                        if (!filePaths.contains(r.relativePath())) {
                            if (rejectedFilePaths.contains(r.relativePath())) {
                                // そのファイルの files.jsonl の行を誤りとして示してあるので、連鎖した誤りは出さない
                                return;
                            }
                            throw new RecordException("relativePath", "files.jsonl にないファイルのメソッドです。");
                        }
                        if (!signatures.add(r.signature())) {
                            throw new RecordException("signature", "signature が重なっています。");
                        }
                        methodInMethodSums.merge(r.relativePath(), r.inMethod(), LineCounts::plus);
                        methods.add(new AllocationInput.MethodInput(
                                r.signature(),
                                r.relativePath(),
                                r.signature().declaringType(),
                                r.annotations(),
                                r.implicitRole(),
                                r.inMethod()));
                    });
            checkInMethodSums();
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.REACH),
                    IntermediateRecords.REACH_FIELDS,
                    problems,
                    IntermediateRecords::reach,
                    (r, line) -> {
                        if (!featureIds.contains(r.featureId())) {
                            throw new RecordException(
                                    "featureId", "features.jsonl にない機能 ID「" + r.featureId() + "」を指しています。");
                        }
                        if (!reachKeys.add(r.featureId() + " " + r.signature().text())) {
                            throw new RecordException("signature", "同じ機能とメソッドの到達が重なっています。");
                        }
                        reaches.add(new AllocationInput.ReachInput(
                                r.featureId(), r.signature(), r.reachKind(), r.callCount()));
                    });
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.CALLSITES),
                    IntermediateRecords.CALL_SITE_FIELDS,
                    problems,
                    IntermediateRecords::callSite,
                    (r, line) -> callSiteCount++);
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.UNRESOLVED),
                    IntermediateRecords.UNRESOLVED_FIELDS,
                    problems,
                    IntermediateRecords::unresolved,
                    (r, line) -> {
                        int count = unresolvedCounts.merge(r.call().reason(), 1, Integer::sum);
                        if (count <= IntermediateData.MAX_SAMPLES_PER_REASON) {
                            unresolvedSamples.add(r.call());
                        }
                    });
            IntermediateRecordReader.forEach(
                    file(IntermediateRecordWriter.DIAGNOSTICS),
                    IntermediateRecords.DIAGNOSTIC_FIELDS,
                    problems,
                    IntermediateRecords::diagnostic,
                    (r, line) -> {
                        if (isStageOneOrTwo(r.diagnostic())) {
                            diagnostics.add(r.diagnostic());
                        }
                    });
        }

        /**
         * files.jsonl の inMethod が、そのファイルのメソッドの inMethod の和と等しいことを確かめる。
         *
         * <p>違えば、壊れた中間データを按分の不整合（終了コード 2）と読ませないよう、入力の誤り（files.jsonl のその行）にする。
         * files.jsonl・methods.jsonl の読み込みで既に誤りがあれば、和が欠けて連鎖した誤りになるので確かめない。
         */
        private void checkInMethodSums() {
            if (!problems.isEmpty()) {
                return;
            }
            for (Map.Entry<String, FileInMethod> entry : fileInMethods.entrySet()) {
                LineCounts expected = entry.getValue().inMethod();
                LineCounts sum = methodInMethodSums.getOrDefault(entry.getKey(), LineCounts.ZERO);
                if (!sum.equals(expected)) {
                    problems.add(
                            file(IntermediateRecordWriter.FILES),
                            entry.getValue().line(),
                            "inMethod",
                            "relativePath「" + entry.getKey() + "」の inMethod（" + describe(expected)
                                    + "）が、methods.jsonl のこのファイルのメソッドの inMethod の和（" + describe(sum) + "）と違います。");
                }
            }
        }

        private static String describe(LineCounts counts) {
            return "code " + counts.code() + "・comment " + counts.comment() + "・blank " + counts.blank();
        }
    }

    /**
     * files.jsonl の1ファイルの行番号と inMethod。
     *
     * @param line files.jsonl の行番号
     * @param inMethod そのファイルのメソッドの中の行数
     */
    private record FileInMethod(int line, LineCounts inMethod) {}

    /**
     * レコードを作り、作れなかったときは、その行の relativePath を覚えてから誤りを投げ直す。
     *
     * @param values 項目の値
     * @param rejectedPaths 誤りにした行の relativePath を足す入れ物
     * @param factory レコードの作り方
     * @param <T> レコードの型
     * @return レコード
     */
    private static <T> T rememberPathOnFailure(
            Map<String, Object> values, Set<String> rejectedPaths, IntermediateRecordReader.RecordFactory<T> factory) {
        try {
            return factory.create(values);
        } catch (RecordException e) {
            if (values.get("relativePath") instanceof String path) {
                rejectedPaths.add(path);
            }
            throw e;
        }
    }

    /** ①②の段階の診断か（③の段階の EQUAL_SPLIT_FALLBACK・MESSAGE_FALLBACK を除く。BR6.1）。 */
    static boolean isStageOneOrTwo(Diagnostic diagnostic) {
        return diagnostic.kind() != DiagnosticKind.EQUAL_SPLIT_FALLBACK
                && diagnostic.kind() != DiagnosticKind.MESSAGE_FALLBACK;
    }
}
