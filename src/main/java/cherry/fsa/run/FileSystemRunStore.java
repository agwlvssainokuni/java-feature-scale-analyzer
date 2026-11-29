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

import static cherry.fsa.run.IntermediateRecordWriter.counts;
import static cherry.fsa.run.IntermediateRecordWriter.head;
import static cherry.fsa.run.IntermediateRecordWriter.signatures;
import static cherry.fsa.run.IntermediateRecordWriter.stringOrNull;
import static cherry.fsa.run.IntermediateRecordWriter.strings;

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
import cherry.fsa.run.IntermediateRecordWriter.JsonLines;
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
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ファイルシステムに実行のディレクトリと中間データを書く実装（BR7、NFR5.6・NFR5.7）。
 *
 * <p>出力先は正規化（{@code ..} を解いた絶対パス）してから使う。実行のディレクトリの中には固定の名前のファイルだけを {@code CREATE_NEW} で作る。途中で失敗しても実行のディレクトリは消さない（原因を調べられるように）。
 */
final class FileSystemRunStore implements RunStore {

    private static final Logger LOG = LoggerFactory.getLogger(FileSystemRunStore.class);

    private final Clock clock;
    private final RandomGenerator random;
    private final String toolVersion;

    FileSystemRunStore(Clock clock, RandomGenerator random, String toolVersion) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
        this.toolVersion = Objects.requireNonNull(toolVersion, "toolVersion");
    }

    @Override
    public Run createRun(EffectiveSettings settings, String sourceRunId) {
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
        String version = run.rulesetVersion();

        List<FeatureDefinition> sortedFeatures = new ArrayList<>(features);
        sortedFeatures.sort(Comparator.comparing(FeatureDefinition::featureId));
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.FEATURES))) {
            for (FeatureDefinition feature : sortedFeatures) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("featureId", feature.featureId());
                    stringOrNull(g, "description", feature.description());
                    strings(
                            g,
                            "entrypoints",
                            feature.entrypoints().stream()
                                    .map(MethodSelector::text)
                                    .toList());
                });
            }
        }

        writePlatformRules(directory, id, version, platformRules);

        Map<String, String> modules = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            modules.put(file.relativePath(), file.modulePath());
        }
        List<FileMeasurement> files = new ArrayList<>(structure.files());
        files.sort(Comparator.comparing(FileMeasurement::relativePath));
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.FILES))) {
            for (FileMeasurement file : files) {
                LineCounts inMethod = file.sixBucketCounts().inMethod();
                LineCounts outside = file.sixBucketCounts().outsideMethod();
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("relativePath", file.relativePath());
                    g.writeStringProperty("module", modules.getOrDefault(file.relativePath(), "."));
                    g.writeStringProperty("parseStatus", file.parseStatus().name());
                    stringOrNull(g, "parseFailureReason", file.parseFailureReason());
                    counts(g, "totals", inMethod.plus(outside).plus(file.unattributed()));
                    counts(g, "inMethod", inMethod);
                    counts(g, "outsideMethod", outside);
                    counts(g, "unattributed", file.unattributed());
                });
            }
        }

        List<TypeUnit> types = new ArrayList<>(structure.types());
        types.sort(Comparator.comparing(TypeUnit::fqcn));
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.TYPES))) {
            for (TypeUnit type : types) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("fqcn", type.fqcn());
                    g.writeStringProperty("relativePath", type.relativePath());
                    strings(g, "annotations", type.annotations());
                    strings(g, "supertypes", type.supertypes());
                    g.writeBooleanProperty("isInterface", type.isInterface());
                    g.writeBooleanProperty("isSpringComponent", type.isSpringComponent());
                });
            }
        }

        List<MethodUnit> methods = new ArrayList<>(structure.methods());
        methods.sort(Comparator.comparing(MethodUnit::signature));
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.METHODS))) {
            for (MethodUnit method : methods) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("signature", method.signature().text());
                    g.writeStringProperty("relativePath", method.relativePath());
                    g.writeNumberProperty("startLine", method.startLine());
                    g.writeNumberProperty("endLine", method.endLine());
                    g.writeStringProperty("implicitRole", method.implicitRole().name());
                    counts(g, "inMethod", method.inMethod());
                    strings(g, "annotations", method.annotations());
                });
            }
        }

        List<CallSite> callSites = new ArrayList<>(callGraph.callSites());
        callSites.sort(CALL_SITE_ORDER);
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.CALLSITES))) {
            for (CallSite site : callSites) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("callSiteId", site.callSiteId());
                    g.writeStringProperty("caller", site.caller().text());
                    g.writeStringProperty("callee", site.callee().text());
                    g.writeStringProperty("relativePath", site.relativePath());
                    g.writeNumberProperty("line", site.line());
                    g.writeNumberProperty("column", site.column());
                    g.writeNumberProperty("dispatchTargetCount", site.dispatchTargetCount());
                });
            }
        }

        List<UnresolvedCall> unresolved = new ArrayList<>(callGraph.unresolved());
        unresolved.sort(UNRESOLVED_ORDER);
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.UNRESOLVED))) {
            for (UnresolvedCall call : unresolved) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("callSiteId", call.callSiteId());
                    g.writeStringProperty("caller", call.caller().text());
                    g.writeStringProperty("expressionText", call.expressionText());
                    g.writeStringProperty("reason", call.reason().name());
                    g.writeStringProperty("relativePath", call.relativePath());
                    g.writeNumberProperty("line", call.line());
                });
            }
        }

        List<FeatureReach> reaches = new ArrayList<>(reach.reaches());
        reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature));
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.REACH))) {
            for (FeatureReach r : reaches) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("featureId", r.featureId());
                    g.writeStringProperty("signature", r.signature().text());
                    g.writeStringProperty("reachKind", r.reachKind().name());
                    g.writeNumberProperty("callCount", r.callCount());
                    signatures(g, "shortestPath", r.shortestPath());
                });
            }
        }

        writeDiagnosticsFile(directory, id, version, diagnostics);

        // run.json を最後に書く：これがあれば中間データが最後まで書けている（security-design.md 3）
        writeRunJson(directory, run, EntrypointDigest.digestOf(features));
        LOG.debug("wrote intermediate data to {}", directory);
    }

    @Override
    public void writeDiagnostics(Run run, List<Diagnostic> diagnostics) {
        Path file = run.runDirectory()
                .resolve(IntermediateRecordWriter.DIRECTORY)
                .resolve(IntermediateRecordWriter.DIAGNOSTICS);
        if (diagnostics.isEmpty()) {
            return;
        }
        try (JsonLines out = IntermediateRecordWriter.append(file)) {
            for (Diagnostic diagnostic : diagnostics) {
                out.write(g -> IntermediateRecordWriter.diagnostic(g, run.runId(), run.rulesetVersion(), diagnostic));
            }
        }
    }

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

    /** intermediate/ を新しく作る（既にあれば内部の誤り）。 */
    static Path intermediateDirectory(Run run) {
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

    static void writePlatformRules(Path directory, String id, String version, List<PlatformRuleInput> rules) {
        try (JsonLines out =
                IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.PLATFORM_RULES))) {
            // 規則は定義に書いた順のまま（最初に当てはまった規則を使うため、順に意味がある）
            for (PlatformRuleInput rule : rules) {
                out.write(g -> {
                    head(g, id, version);
                    g.writeStringProperty("ruleId", rule.ruleId());
                    g.writeStringProperty("granularity", rule.granularity().name());
                    g.writeStringProperty("matchBy", rule.matchBy().name());
                    g.writeStringProperty("pattern", rule.pattern());
                });
            }
        }
    }

    static void writeDiagnosticsFile(Path directory, String id, String version, List<Diagnostic> diagnostics) {
        try (JsonLines out = IntermediateRecordWriter.create(directory.resolve(IntermediateRecordWriter.DIAGNOSTICS))) {
            for (Diagnostic diagnostic : diagnostics) {
                out.write(g -> IntermediateRecordWriter.diagnostic(g, id, version, diagnostic));
            }
        }
    }

    static void writeRunJson(Path directory, Run run, String digest) {
        IntermediateRecordWriter.writePretty(
                directory.resolve(IntermediateRecordWriter.RUN_JSON),
                g -> IntermediateRecordWriter.runJson(g, run, digest));
    }
}
