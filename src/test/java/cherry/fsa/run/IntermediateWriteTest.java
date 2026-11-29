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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.SixBucketCounts;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.scan.Module;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 中間データの書き出し（BR7.2、NFR5.6・NFR5.7、security-design.md 2・3）。 */
class IntermediateWriteTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC);
    private static final MethodSignature PLACE = new MethodSignature("a.A", "place", List.of("java.lang.String"));
    private static final MethodSignature HELPER = new MethodSignature("a.B", "help", List.of());

    @TempDir
    Path temp;

    private static RandomGenerator fixed(int value) {
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                return value;
            }

            @Override
            public int nextInt() {
                return value;
            }
        };
    }

    private EffectiveSettings settings() {
        return new EffectiveSettings(
                EffectiveSettings.Command.ANALYZE,
                temp.resolve("project"),
                temp.resolve("entrypoints.yaml"),
                temp.resolve("out"),
                AllocationMode.CALL_COUNT,
                "2.0",
                "en",
                Map.of(
                        "allocation",
                        EffectiveSettings.ValueSource.ARGUMENT,
                        "lang",
                        EffectiveSettings.ValueSource.CONFIG),
                null,
                null,
                EffectiveSettings.DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private Run newRun() {
        return new FileSystemRunStore(CLOCK, fixed(0x1a2b3c4d), "0.1.0").createRun(settings());
    }

    private static List<FeatureDefinition> features() {
        return List.of(
                new FeatureDefinition("ORDER_PLACE", "受注登録", List.of(MethodSelector.parse("a.A#place"))),
                new FeatureDefinition("ADMIN", null, List.of(MethodSelector.parse("a.B#help()"))));
    }

    private void write(RunStore store, Run run, String relativePath, String expressionText) {
        store.writeIntermediate(
                run,
                new ScanResult(
                        List.of(new Module(".", Module.BuildSystem.NONE, Set.of(), false)),
                        List.of(new SourceFile(relativePath, "web", false, temp.resolve("A.java"))),
                        List.of()),
                new StructureResult(
                        List.of(new FileMeasurement(
                                relativePath,
                                new SixBucketCounts(new LineCounts(4, 1, 0), new LineCounts(1, 15, 1)),
                                new LineCounts(0, 1, 0),
                                ParseStatus.PARSED,
                                null)),
                        List.of(
                                new MethodUnit(
                                        PLACE,
                                        "a.A",
                                        relativePath,
                                        20,
                                        22,
                                        new LineCounts(3, 1, 0),
                                        List.of("org.example.Post"),
                                        ImplicitRole.ENTRY_POINT,
                                        MethodUnit.Kind.METHOD,
                                        true,
                                        false),
                                new MethodUnit(
                                        HELPER,
                                        "a.B",
                                        relativePath,
                                        24,
                                        24,
                                        new LineCounts(1, 0, 0),
                                        List.of(),
                                        ImplicitRole.NORMAL,
                                        MethodUnit.Kind.METHOD,
                                        true,
                                        false)),
                        List.of(new TypeUnit(
                                "a.A",
                                relativePath,
                                TypeUnit.Kind.CLASS,
                                List.of("org.example.Rest"),
                                List.of(),
                                false,
                                true,
                                null)),
                        ParsedSources.empty(),
                        List.of()),
                new CallGraph(
                        List.of(new CallSite(relativePath + ":21:9", PLACE, HELPER, relativePath, 21, 9, 1)),
                        List.of(new UnresolvedCall(
                                relativePath + ":21:20",
                                PLACE,
                                expressionText,
                                UnresolvedCall.Reason.NOT_IN_SOURCE,
                                relativePath,
                                21)),
                        List.of(),
                        0,
                        List.of()),
                new ReachResult(
                        List.of(
                                new FeatureReach("ORDER_PLACE", PLACE, ReachKind.ENTRY_POINT, 0, List.of(PLACE)),
                                new FeatureReach("ORDER_PLACE", HELPER, ReachKind.DIRECT, 1, List.of(PLACE, HELPER))),
                        List.of(),
                        List.of()),
                features(),
                List.of(new PlatformRuleInput("util", Granularity.CLASS, "Util", MatchBy.SUFFIX)),
                List.of(Diagnostic.warning(DiagnosticKind.CALL_UNRESOLVED, relativePath, 21, "unresolved x()")));
    }

    private static List<String> lines(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8).lines().toList();
    }

    @Test
    void writesEveryFileWithRunIdAndRulesetVersionInUtf8AndLf() throws IOException {
        RunStore store = new FileSystemRunStore(CLOCK, fixed(0x1a2b3c4d), "0.1.0");
        Run run = store.createRun(settings());

        write(store, run, "web/src/A.java", "x.y()");

        Path intermediate = run.runDirectory().resolve("intermediate");
        try (Stream<Path> files = Files.list(intermediate)) {
            assertThat(files.map(p -> p.getFileName().toString()).sorted().toList())
                    .containsExactly(
                            "callsites.jsonl",
                            "diagnostics.jsonl",
                            "features.jsonl",
                            "files.jsonl",
                            "methods.jsonl",
                            "platform-rules.jsonl",
                            "reach.jsonl",
                            "run.json",
                            "types.jsonl",
                            "unresolved.jsonl");
        }
        JsonMapper mapper = JsonMapper.shared();
        try (Stream<Path> files = Files.list(intermediate)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".jsonl")).toList()) {
                byte[] bytes = Files.readAllBytes(file);
                assertThat(new String(bytes, StandardCharsets.UTF_8))
                        .as(file.toString())
                        .doesNotContain("\r");
                for (String line : lines(file)) {
                    JsonNode node = mapper.readTree(line);
                    assertThat(node.get("runId").asString())
                            .as(file + " " + line)
                            .isEqualTo(run.runId());
                    assertThat(node.get("rulesetVersion").asString()).isEqualTo("2.0");
                }
            }
        }
        // E5 の列の順で、キーを1つずつ書く
        assertThat(lines(intermediate.resolve("files.jsonl")))
                .containsExactly("{\"runId\":\"20261128T100000Z-1a2b3c4d\",\"rulesetVersion\":\"2.0\","
                        + "\"relativePath\":\"web/src/A.java\",\"module\":\"web\",\"parseStatus\":\"PARSED\","
                        + "\"parseFailureReason\":null,\"totals\":{\"code\":5,\"comment\":17,\"blank\":1},"
                        + "\"inMethod\":{\"code\":4,\"comment\":1,\"blank\":0},"
                        + "\"outsideMethod\":{\"code\":1,\"comment\":15,\"blank\":1},"
                        + "\"unattributed\":{\"code\":0,\"comment\":1,\"blank\":0}}");
        // 機能は featureId の辞書順、日本語は UTF-8 のまま
        assertThat(lines(intermediate.resolve("features.jsonl")))
                .containsExactly(
                        "{\"runId\":\"20261128T100000Z-1a2b3c4d\",\"rulesetVersion\":\"2.0\",\"featureId\":\"ADMIN\","
                                + "\"description\":null,\"entrypoints\":[\"a.B#help()\"]}",
                        "{\"runId\":\"20261128T100000Z-1a2b3c4d\",\"rulesetVersion\":\"2.0\",\"featureId\":\"ORDER_PLACE\","
                                + "\"description\":\"受注登録\",\"entrypoints\":[\"a.A#place\"]}");
        assertThat(lines(intermediate.resolve("reach.jsonl")).get(1))
                .contains("\"shortestPath\":[\"a.A#place(java.lang.String)\",\"a.B#help()\"]");
        assertThat(lines(intermediate.resolve("platform-rules.jsonl")))
                .singleElement()
                .asString()
                .endsWith("\"ruleId\":\"util\",\"granularity\":\"CLASS\",\"matchBy\":\"SUFFIX\",\"pattern\":\"Util\"}");
    }

    @Test
    void runJsonIsWrittenLastWithSettingsAndDigest() throws IOException {
        RunStore store = new FileSystemRunStore(CLOCK, fixed(7), "0.1.0");
        Run run = store.createRun(settings());

        write(store, run, "A.java", "x()");

        Path runJson = run.runDirectory().resolve("intermediate/run.json");
        String text = Files.readString(runJson, StandardCharsets.UTF_8);
        assertThat(text).doesNotContain("\r").endsWith("}\n").contains("\n  \"runId\"");
        JsonNode node = JsonMapper.shared().readTree(text);
        assertThat(node.get("schemaVersion").asString()).isEqualTo("1.0");
        assertThat(node.get("startedAt").asString()).isEqualTo("2026-11-28T10:00:00Z");
        assertThat(node.get("sourceRunId").isNull()).isTrue();
        assertThat(node.get("toolVersion").asString()).isEqualTo("0.1.0");
        assertThat(node.get("entrypointDefinitionDigest").asString()).isEqualTo(EntrypointDigest.digestOf(features()));
        JsonNode s = node.get("settings");
        assertThat(s.get("command").asString()).isEqualTo("analyze");
        assertThat(s.get("allocation").asString()).isEqualTo("CALL_COUNT");
        assertThat(s.get("lang").asString()).isEqualTo("en");
        assertThat(s.get("format").toString()).isEqualTo("[\"jsonl\",\"csv\",\"md\"]");
        assertThat(s.get("sourceOfEachValue").get("lang").asString()).isEqualTo("config");
        assertThat(s.get("sourceOfEachValue").get("allocation").asString()).isEqualTo("argument");
        assertThat(Files.getLastModifiedTime(runJson).toMillis())
                .isGreaterThanOrEqualTo(Files.getLastModifiedTime(runJson.resolveSibling("diagnostics.jsonl"))
                        .toMillis());
    }

    @Test
    void stageThreeDiagnosticsAreAppendedToTheSameFile() throws IOException {
        RunStore store = new FileSystemRunStore(CLOCK, fixed(1), "v");
        Run run = store.createRun(settings());
        write(store, run, "A.java", "x()");

        store.writeDiagnostics(
                run, List.of(Diagnostic.info(DiagnosticKind.EQUAL_SPLIT_FALLBACK, "A.java", null, "split equally")));
        store.writeDiagnostics(run, List.of());

        List<String> lines = lines(run.runDirectory().resolve("intermediate/diagnostics.jsonl"));
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0)).contains("\"kind\":\"CALL_UNRESOLVED\"", "\"line\":21");
        assertThat(lines.get(1))
                .isEqualTo("{\"runId\":\"20261128T100000Z-00000001\",\"rulesetVersion\":\"2.0\",\"severity\":\"INFO\","
                        + "\"kind\":\"EQUAL_SPLIT_FALLBACK\",\"relativePath\":\"A.java\",\"line\":null,"
                        + "\"message\":\"split equally\"}");
    }

    @Test
    void appendingWithoutIntermediateDataIsAnInternalError() {
        Run run = newRun();

        assertThatThrownBy(() -> RunStore.create(CLOCK, fixed(1), "v")
                        .writeDiagnostics(
                                run, List.of(Diagnostic.info(DiagnosticKind.MESSAGE_FALLBACK, null, null, "x"))))
                .isInstanceOf(FsaInternalException.class);
    }

    @Test
    void aFileWithTheSameNameInTheRunDirectoryIsAnInternalError() throws IOException {
        RunStore store = new FileSystemRunStore(CLOCK, fixed(2), "v");
        Run run = store.createRun(settings());
        Files.writeString(run.runDirectory().resolve("intermediate"), "someone else");

        assertThatThrownBy(() -> write(store, run, "A.java", "x()")).isInstanceOf(FsaInternalException.class);
        // 途中で失敗しても実行のディレクトリは残す
        assertThat(run.runDirectory()).isDirectory();
        assertThat(run.runDirectory().resolve("intermediate")).hasContent("someone else");
    }

    @Test
    void valuesAreNeverUsedAsFileNames() throws IOException {
        RunStore store = new FileSystemRunStore(CLOCK, fixed(3), "v");
        Run run = store.createRun(settings());

        write(store, run, "../../evil/A.java", "../../../etc/passwd");

        try (Stream<Path> all = Files.walk(temp)) {
            assertThat(all.map(p -> temp.relativize(p).toString().replace('\\', '/')))
                    .noneMatch(p -> p.contains("evil") || p.contains("passwd"));
        }
        assertThat(lines(run.runDirectory().resolve("intermediate/unresolved.jsonl")))
                .singleElement()
                .asString()
                .contains("\"expressionText\":\"../../../etc/passwd\"");
    }

    @Test
    void digestDoesNotDependOnHowTheDefinitionIsWritten() throws IOException {
        Path yaml = Files.writeString(temp.resolve("e.yaml"), """
                # コメント
                features:
                  - featureId: B
                    entrypoints:
                      - method: a.A#y
                      - method: a.A#x(java.lang.String)
                  - featureId: A
                    description: 説明
                    entrypoints:
                      - method: a.A#z
                """);
        Path json = Files.writeString(
                temp.resolve("e.json"),
                "{\"features\": [{\"featureId\": \"A\", \"description\": \"説明\", \"entrypoints\": [{\"method\": \"a.A#z\"}]},"
                        + "\n {\"featureId\":\"B\",\"entrypoints\":[{\"method\":\"a.A#x(java.lang.String)\"},"
                        + "{\"method\":\"a.A#y\"}]}]}");
        DefinitionLoader loader = DefinitionLoader.create();

        String fromYaml = EntrypointDigest.digestOf(loader.loadEntrypoints(yaml));
        String fromJson = EntrypointDigest.digestOf(loader.loadEntrypoints(json));

        assertThat(fromYaml).isEqualTo(fromJson).matches("sha256:[0-9a-f]{64}");
        // 中身が違えば digest も違う（説明が変わった・起点が減った）
        assertThat(EntrypointDigest.digestOf(List.of(
                        new FeatureDefinition("A", null, List.of(MethodSelector.parse("a.A#z"))),
                        new FeatureDefinition(
                                "B",
                                null,
                                List.of(
                                        MethodSelector.parse("a.A#y"),
                                        MethodSelector.parse("a.A#x(java.lang.String)"))))))
                .isNotEqualTo(fromYaml);
        // 同じ起点の重なりは1つにまとめ、説明がないことと空の説明は同じ
        assertThat(EntrypointDigest.digestOf(List.of(new FeatureDefinition(
                        "A", null, List.of(MethodSelector.parse("a.A#z"), MethodSelector.parse("a.A#z"))))))
                .isEqualTo(EntrypointDigest.digestOf(
                        List.of(new FeatureDefinition("A", "", List.of(MethodSelector.parse("a.A#z"))))));
    }
}
