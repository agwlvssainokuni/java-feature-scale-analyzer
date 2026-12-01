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

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.run.IntermediateRecordReader.FieldType;
import cherry.fsa.run.IntermediateRecordReader.Problems;
import cherry.fsa.run.IntermediateRecordReader.RecordFactory;
import cherry.fsa.run.IntermediateRecordWriter.JsonLines;
import cherry.fsa.run.IntermediateRecords.CallSiteRecord;
import cherry.fsa.run.IntermediateRecords.FeatureRecord;
import cherry.fsa.run.IntermediateRecords.FileRecord;
import cherry.fsa.run.IntermediateRecords.Head;
import cherry.fsa.run.IntermediateRecords.MethodRecord;
import cherry.fsa.run.IntermediateRecords.ReachRecord;
import cherry.fsa.run.IntermediateRecords.TypeRecord;
import cherry.fsa.run.IntermediateRecords.UnresolvedRecord;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JsonGenerator;

/**
 * ファイルシステムに実行のディレクトリと中間データを書き、読む実装（BR6・BR7、NFR5.6・NFR5.7・NFR10.9〜NFR10.11）。
 *
 * <p>出力先は正規化（{@code ..} を解いた絶対パス）してから使う。実行のディレクトリの中には固定の名前のファイルだけを {@code CREATE_NEW} で作る。途中で失敗しても実行のディレクトリは消さない（原因を調べられるように）。
 */
final class FileSystemRunStore implements RunStore {

    private static final Logger LOG = LoggerFactory.getLogger(FileSystemRunStore.class);

    /** 呼び出し箇所の順（ファイル・行・列・呼び出し先・呼び出し元）。 */
    static final Comparator<CallSite> CALL_SITE_ORDER = Comparator.comparing(CallSite::relativePath)
            .thenComparingInt(CallSite::line)
            .thenComparingInt(CallSite::column)
            .thenComparing(CallSite::callee)
            .thenComparing(CallSite::caller);

    /** 未解決の呼び出しの順（ファイル・行・呼び出し箇所・呼び出し元）。 */
    static final Comparator<UnresolvedCall> UNRESOLVED_ORDER = Comparator.comparing(UnresolvedCall::relativePath)
            .thenComparingInt(UnresolvedCall::line)
            .thenComparing(UnresolvedCall::callSiteId)
            .thenComparing(UnresolvedCall::caller);

    private final Clock clock;
    private final RandomGenerator random;
    private final String toolVersion;

    FileSystemRunStore(Clock clock, RandomGenerator random, String toolVersion) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
        this.toolVersion = Objects.requireNonNull(toolVersion, "toolVersion");
    }

    @Override
    public Run createRun(EffectiveSettings settings, @Nullable String sourceRunId) {
        Path outputDir = settings.outputDir().toAbsolutePath().normalize();
        Instant startedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        RunDirectories.Created created = RunDirectories.create(outputDir, startedAt, random);
        return new Run(
                created.runId(),
                settings.rulesetVersion(),
                startedAt,
                toolVersion,
                created.directory(),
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
            List<PlatformRuleInput> platformRules,
            List<Diagnostic> diagnostics) {
        Path directory = intermediateDirectory(run);
        String id = run.runId();
        Head head = new Head(id, run.rulesetVersion());

        List<FeatureRecord> featureRecords = new ArrayList<>();
        for (FeatureDefinition feature : features) {
            featureRecords.add(new FeatureRecord(
                    head,
                    feature.featureId(),
                    feature.description(),
                    feature.entrypoints().stream().map(MethodSelector::text).toList()));
        }
        featureRecords.sort(Comparator.comparing(FeatureRecord::featureId));
        writeAll(
                directory.resolve(IntermediateRecordWriter.FEATURES),
                featureRecords,
                (g, r) -> IntermediateRecords.write(g, id, r));

        writePlatformRules(directory, id, run.rulesetVersion(), platformRules);

        Map<String, String> modules = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            modules.put(file.relativePath(), file.modulePath());
        }
        List<FileRecord> fileRecords = new ArrayList<>();
        for (FileMeasurement file : structure.files()) {
            LineCounts inMethod = file.sixBucketCounts().inMethod();
            LineCounts outside = file.sixBucketCounts().outsideMethod();
            fileRecords.add(new FileRecord(
                    head,
                    file.relativePath(),
                    modules.getOrDefault(file.relativePath(), "."),
                    file.parseStatus(),
                    file.parseFailureReason(),
                    inMethod.plus(outside).plus(file.unattributed()),
                    inMethod,
                    outside,
                    file.unattributed()));
        }
        fileRecords.sort(Comparator.comparing(FileRecord::relativePath));
        writeAll(
                directory.resolve(IntermediateRecordWriter.FILES),
                fileRecords,
                (g, r) -> IntermediateRecords.write(g, id, r));

        List<TypeRecord> typeRecords = new ArrayList<>();
        for (TypeUnit type : structure.types()) {
            typeRecords.add(new TypeRecord(
                    head,
                    type.fqcn(),
                    type.relativePath(),
                    type.annotations(),
                    type.supertypes(),
                    type.isInterface(),
                    type.isSpringComponent()));
        }
        typeRecords.sort(Comparator.comparing(TypeRecord::fqcn));
        writeAll(
                directory.resolve(IntermediateRecordWriter.TYPES),
                typeRecords,
                (g, r) -> IntermediateRecords.write(g, id, r));

        List<MethodRecord> methodRecords = new ArrayList<>();
        for (MethodUnit method : structure.methods()) {
            methodRecords.add(new MethodRecord(
                    head,
                    method.signature(),
                    method.relativePath(),
                    method.startLine(),
                    method.endLine(),
                    method.implicitRole(),
                    method.inMethod(),
                    method.annotations()));
        }
        methodRecords.sort(Comparator.comparing(MethodRecord::signature));
        writeAll(
                directory.resolve(IntermediateRecordWriter.METHODS),
                methodRecords,
                (g, r) -> IntermediateRecords.write(g, id, r));

        List<CallSite> callSites = new ArrayList<>(callGraph.callSites());
        callSites.sort(CALL_SITE_ORDER);
        writeAll(
                directory.resolve(IntermediateRecordWriter.CALLSITES),
                callSites,
                (g, site) -> IntermediateRecords.write(
                        g,
                        id,
                        new CallSiteRecord(
                                head,
                                site.callSiteId(),
                                site.caller(),
                                site.callee(),
                                site.relativePath(),
                                site.line(),
                                site.column(),
                                site.dispatchTargetCount())));

        List<UnresolvedCall> unresolved = new ArrayList<>(callGraph.unresolved());
        unresolved.sort(UNRESOLVED_ORDER);
        writeAll(
                directory.resolve(IntermediateRecordWriter.UNRESOLVED),
                unresolved,
                (g, call) -> IntermediateRecords.write(g, id, new UnresolvedRecord(head, call)));

        List<FeatureReach> reaches = new ArrayList<>(reach.reaches());
        reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature));
        writeAll(
                directory.resolve(IntermediateRecordWriter.REACH),
                reaches,
                (g, r) -> IntermediateRecords.write(
                        g,
                        id,
                        new ReachRecord(
                                head, r.featureId(), r.signature(), r.reachKind(), r.callCount(), r.shortestPath())));

        writeAll(
                directory.resolve(IntermediateRecordWriter.DIAGNOSTICS),
                diagnostics,
                (g, d) -> IntermediateRecordWriter.diagnostic(g, id, run.rulesetVersion(), d));

        // run.json を最後に書く：これがあれば中間データが最後まで書けている（security-design.md 3）
        writeRunJson(directory, run, EntrypointDigest.digestOf(features));
        LOG.debug("wrote intermediate data to {}", directory);
    }

    @Override
    public void writeDiagnostics(Run run, List<Diagnostic> diagnostics) {
        if (diagnostics.isEmpty()) {
            return;
        }
        Path file = run.runDirectory()
                .resolve(IntermediateRecordWriter.DIRECTORY)
                .resolve(IntermediateRecordWriter.DIAGNOSTICS);
        try (JsonLines out = IntermediateRecordWriter.append(file)) {
            for (Diagnostic diagnostic : diagnostics) {
                out.write(g -> IntermediateRecordWriter.diagnostic(g, run.runId(), run.rulesetVersion(), diagnostic));
            }
        }
    }

    @Override
    public IntermediateData readIntermediate(Path runDirectory) {
        return IntermediateDataReader.read(runDirectory);
    }

    @Override
    public void writeIntermediateFrom(Run run, IntermediateData source, List<PlatformRuleInput> platformRules) {
        Path from = source.run().runDirectory().resolve(IntermediateRecordWriter.DIRECTORY);
        Path directory = intermediateDirectory(run);
        String id = run.runId();
        Problems problems = new Problems();

        // ①②の結果は元のレコードを写し、runId だけを新しい実行 ID に書き換える（rulesetVersion は①②を計算したときの値のまま。BR6.1）
        copy(
                from,
                directory,
                IntermediateRecordWriter.FEATURES,
                IntermediateRecords.FEATURE_FIELDS,
                problems,
                IntermediateRecords::feature,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.FILES,
                IntermediateRecords.FILE_FIELDS,
                problems,
                IntermediateRecords::file,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.TYPES,
                IntermediateRecords.TYPE_FIELDS,
                problems,
                IntermediateRecords::type,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.METHODS,
                IntermediateRecords.METHOD_FIELDS,
                problems,
                IntermediateRecords::method,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.CALLSITES,
                IntermediateRecords.CALL_SITE_FIELDS,
                problems,
                IntermediateRecords::callSite,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.UNRESOLVED,
                IntermediateRecords.UNRESOLVED_FIELDS,
                problems,
                IntermediateRecords::unresolved,
                (g, r) -> IntermediateRecords.write(g, id, r));
        copy(
                from,
                directory,
                IntermediateRecordWriter.REACH,
                IntermediateRecords.REACH_FIELDS,
                problems,
                IntermediateRecords::reach,
                (g, r) -> IntermediateRecords.write(g, id, r));

        // 基盤コード定義は、この実行で使ったもの（--platform を読んだもの、なければ元の platform-rules.jsonl）
        writePlatformRules(directory, id, run.rulesetVersion(), platformRules);

        // 診断は①②の段階のものだけを写す（③の段階の診断は、この実行で writeDiagnostics が足す）
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.DIAGNOSTICS))) {
            IntermediateRecordReader.forEach(
                    from.resolve(IntermediateRecordWriter.DIAGNOSTICS),
                    IntermediateRecords.DIAGNOSTIC_FIELDS,
                    problems,
                    IntermediateRecords::diagnostic,
                    (record, line) -> {
                        if (IntermediateDataReader.isStageOneOrTwo(record.diagnostic())) {
                            out.write(g -> IntermediateRecordWriter.diagnostic(
                                    g, id, record.head().rulesetVersion(), record.diagnostic()));
                        }
                    });
        }
        problems.throwIfAny();

        writeRunJson(directory, run, source.entrypointDefinitionDigest());
        LOG.debug("copied intermediate data from {} to {}", from, directory);
    }

    /** 元の実行の jsonl を1行ずつ読み、新しい実行に書く（全体をメモリに載せない。security-design.md 6）。 */
    private static <T> void copy(
            Path from,
            Path to,
            String name,
            Map<String, FieldType> fields,
            Problems problems,
            RecordFactory<T> factory,
            BiConsumer<JsonGenerator, T> writer) {
        try (JsonLines out = IntermediateRecordWriter.create(to.resolve(name))) {
            IntermediateRecordReader.forEach(
                    from.resolve(name),
                    fields,
                    problems,
                    factory,
                    (record, line) -> out.write(g -> writer.accept(g, record)));
        }
    }

    private static <T> void writeAll(Path file, List<T> records, BiConsumer<JsonGenerator, T> writer) {
        try (JsonLines out = IntermediateRecordWriter.create(file)) {
            for (T record : records) {
                out.write(g -> writer.accept(g, record));
            }
        }
    }

    /** intermediate/ を新しく作る（既にあれば内部の誤り）。 */
    private static Path intermediateDirectory(Run run) {
        Path directory = run.runDirectory().resolve(IntermediateRecordWriter.DIRECTORY);
        try {
            Files.createDirectory(directory);
        } catch (FileAlreadyExistsException e) {
            throw new FsaInternalException("intermediate directory already exists: " + directory, e);
        } catch (IOException e) {
            throw new FsaInternalException("cannot create " + directory + ": " + e, e);
        }
        return directory;
    }

    private static void writePlatformRules(Path directory, String id, String version, List<PlatformRuleInput> rules) {
        // 規則は定義に書いた順のまま（最初に当てはまった規則を使うため、順に意味がある）
        writeAll(
                directory.resolve(IntermediateRecordWriter.PLATFORM_RULES),
                rules,
                (g, rule) -> IntermediateRecords.write(g, id, version, rule));
    }

    private static void writeRunJson(Path directory, Run run, String digest) {
        IntermediateRecordWriter.writePretty(
                directory.resolve(IntermediateRecordWriter.RUN_JSON),
                g -> IntermediateRecordWriter.runJson(g, run, digest));
    }
}
