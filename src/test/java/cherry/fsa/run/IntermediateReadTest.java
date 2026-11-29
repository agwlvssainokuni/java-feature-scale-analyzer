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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaSchemaMismatchException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.InputProblem;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.SixBucketCounts;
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
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 中間データの読み込みと写し（BR6.1、NFR10.9〜NFR10.11、security-design.md 4、cicd-pipeline.md 2）。 */
class IntermediateReadTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-28T10:00:00Z"), ZoneOffset.UTC);
    private static final MethodSignature PLACE = new MethodSignature("a.web.Ctl", "place", List.of("java.lang.String"));
    private static final MethodSignature FORMAT = new MethodSignature("a.web.TextUtil", "format", List.of());
    private static final MethodSignature LEGACY = new MethodSignature("a.web.Ctl", "legacy", List.of());

    @TempDir
    Path temp;

    private RunStore store;
    private Run source;
    private Path intermediate;

    private static RandomGenerator counter() {
        return new RandomGenerator() {
            private int next = 1;

            @Override
            public long nextLong() {
                return nextInt();
            }

            @Override
            public int nextInt() {
                return next++;
            }
        };
    }

    private static EffectiveSettings settings(Path outputDir) {
        return new EffectiveSettings(
                EffectiveSettings.Command.ANALYZE,
                outputDir.resolveSibling("project"),
                outputDir.resolveSibling("entrypoints.yaml"),
                outputDir,
                AllocationMode.EQUAL_REACH,
                "1.0",
                "ja",
                Map.of("outputDir", EffectiveSettings.ValueSource.ARGUMENT),
                null,
                null,
                EffectiveSettings.DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    private static final List<FeatureDefinition> FEATURES = List.of(
            new FeatureDefinition("PLACE", "受注", List.of(MethodSelector.parse("a.web.Ctl#place"))),
            new FeatureDefinition("ADMIN", null, List.of(MethodSelector.parse("a.web.Ctl#legacy()"))));

    private static final List<PlatformRuleInput> RULES =
            List.of(new PlatformRuleInput("util", Granularity.CLASS, "Util", MatchBy.SUFFIX));

    private static final StructureResult STRUCTURE = new StructureResult(
            List.of(
                    new FileMeasurement(
                            "web/Ctl.java",
                            new SixBucketCounts(new LineCounts(6, 1, 1), new LineCounts(2, 15, 1)),
                            new LineCounts(0, 1, 0),
                            ParseStatus.PARSED,
                            null),
                    new FileMeasurement(
                            "web/TextUtil.java",
                            new SixBucketCounts(new LineCounts(2, 0, 0), new LineCounts(1, 15, 0)),
                            LineCounts.ZERO,
                            ParseStatus.PARSED,
                            null),
                    new FileMeasurement(
                            "web/Broken.java",
                            new SixBucketCounts(LineCounts.ZERO, new LineCounts(3, 1, 0)),
                            LineCounts.ZERO,
                            ParseStatus.UNPARSED,
                            "syntax error")),
            List.of(
                    new MethodUnit(
                            PLACE,
                            "a.web.Ctl",
                            "web/Ctl.java",
                            20,
                            24,
                            new LineCounts(4, 1, 1),
                            List.of(),
                            ImplicitRole.ENTRY_POINT,
                            MethodUnit.Kind.METHOD,
                            true,
                            false),
                    new MethodUnit(
                            LEGACY,
                            "a.web.Ctl",
                            "web/Ctl.java",
                            26,
                            27,
                            new LineCounts(2, 0, 0),
                            List.of(),
                            ImplicitRole.NORMAL,
                            MethodUnit.Kind.METHOD,
                            true,
                            false),
                    new MethodUnit(
                            FORMAT,
                            "a.web.TextUtil",
                            "web/TextUtil.java",
                            18,
                            19,
                            new LineCounts(2, 0, 0),
                            List.of(),
                            ImplicitRole.NORMAL,
                            MethodUnit.Kind.METHOD,
                            true,
                            false)),
            List.of(
                    new TypeUnit(
                            "a.web.Ctl",
                            "web/Ctl.java",
                            TypeUnit.Kind.CLASS,
                            List.of("x.Rest"),
                            List.of(),
                            false,
                            true,
                            null),
                    new TypeUnit(
                            "a.web.TextUtil",
                            "web/TextUtil.java",
                            TypeUnit.Kind.CLASS,
                            List.of(),
                            List.of(),
                            false,
                            false,
                            null)),
            ParsedSources.empty(),
            List.of());

    private static final CallGraph GRAPH = new CallGraph(
            List.of(new CallSite("web/Ctl.java:21:9", PLACE, FORMAT, "web/Ctl.java", 21, 9, 1)),
            List.of(
                    new UnresolvedCall(
                            "web/Ctl.java:22:9",
                            PLACE,
                            "a.b()",
                            UnresolvedCall.Reason.NOT_IN_SOURCE,
                            "web/Ctl.java",
                            22),
                    new UnresolvedCall(
                            "web/Ctl.java:23:9", PLACE, "c.d()", UnresolvedCall.Reason.DYNAMIC, "web/Ctl.java", 23)),
            List.of(),
            0,
            List.of());

    private static final ReachResult REACH = new ReachResult(
            List.of(
                    new FeatureReach("PLACE", PLACE, ReachKind.ENTRY_POINT, 0, List.of(PLACE)),
                    new FeatureReach("PLACE", FORMAT, ReachKind.DIRECT, 1, List.of(PLACE, FORMAT)),
                    new FeatureReach("ADMIN", LEGACY, ReachKind.ENTRY_POINT, 0, List.of(LEGACY))),
            List.of(),
            List.of());

    @BeforeEach
    void writeSourceRun() {
        store = new FileSystemRunStore(CLOCK, counter(), "0.1.0");
        source = store.createRun(settings(temp.resolve("out")));
        store.writeIntermediate(
                source,
                new ScanResult(
                        List.of(new Module(".", Module.BuildSystem.NONE, Set.of(), false)),
                        List.of(new SourceFile("web/Ctl.java", "web", false, temp.resolve("Ctl.java"))),
                        List.of()),
                STRUCTURE,
                GRAPH,
                REACH,
                FEATURES,
                RULES,
                List.of(
                        Diagnostic.warning(DiagnosticKind.PARSE_FAILED, "web/Broken.java", null, "syntax error"),
                        Diagnostic.warning(DiagnosticKind.CALL_UNRESOLVED, "web/Ctl.java", 22, "a.b()")));
        store.writeDiagnostics(
                source, List.of(Diagnostic.info(DiagnosticKind.EQUAL_SPLIT_FALLBACK, "web/Ctl.java", null, "x")));
        intermediate = source.runDirectory().resolve("intermediate");
    }

    /** analyze が同じ①②の結果から組み立てる按分の入力（AnalyzeCommand と同じ組み立て方）。 */
    private static AllocationInput analyzeInput(String runId) {
        List<AllocationInput.FileInput> files = new ArrayList<>();
        for (FileMeasurement f : STRUCTURE.files()) {
            files.add(new AllocationInput.FileInput(
                    f.relativePath(),
                    f.parseStatus(),
                    f.sixBucketCounts()
                            .inMethod()
                            .plus(f.sixBucketCounts().outsideMethod())
                            .plus(f.unattributed()),
                    f.sixBucketCounts().outsideMethod(),
                    f.unattributed()));
        }
        return new AllocationInput(
                runId,
                AllocationMode.EQUAL_REACH,
                FEATURES.stream()
                        .map(f -> new AllocationInput.FeatureInput(f.featureId(), f.description()))
                        .toList(),
                files,
                STRUCTURE.methods().stream()
                        .map(m -> new AllocationInput.MethodInput(
                                m.signature(),
                                m.relativePath(),
                                m.declaringType(),
                                m.annotations(),
                                m.implicitRole(),
                                m.inMethod()))
                        .toList(),
                REACH.reaches().stream()
                        .map(r -> new AllocationInput.ReachInput(
                                r.featureId(), r.signature(), r.reachKind(), r.callCount()))
                        .toList(),
                RULES,
                STRUCTURE.types().stream()
                        .map(t -> new AllocationInput.TypeAnnotationInput(t.fqcn(), t.relativePath(), t.annotations()))
                        .toList());
    }

    private Path file(String name) {
        return intermediate.resolve(name);
    }

    private void appendLine(String name, String line) throws IOException {
        Files.writeString(file(name), line + "\n", StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    private void appendBytes(String name, byte[] bytes) throws IOException {
        Files.write(file(name), bytes, StandardOpenOption.APPEND);
    }

    private FsaInputException readFails() {
        try {
            store.readIntermediate(source.runDirectory());
        } catch (FsaInputException e) {
            return e;
        }
        throw new AssertionError("expected an input error");
    }

    private static String head() {
        return "{\"runId\":\"x\",\"rulesetVersion\":\"1.0\",";
    }

    // ---- 正常な中間データ ----

    @Test
    void readsTheSameAllocationInputAsAnalyze() {
        IntermediateData data = store.readIntermediate(source.runDirectory());

        assertThat(data.run().runId()).isEqualTo(source.runId());
        assertThat(data.run().settings().outputDir()).isEqualTo(temp.resolve("out"));
        assertThat(data.run().runDirectory()).isEqualTo(source.runDirectory());
        assertThat(data.entrypointDefinitionDigest()).isEqualTo(EntrypointDigest.digestOf(FEATURES));
        assertThat(data.allocationInput().platformRules()).isEqualTo(RULES);
        assertThat(data.callSiteCount()).isEqualTo(1);
        assertThat(data.unresolvedCountsByReason())
                .containsEntry(UnresolvedCall.Reason.NOT_IN_SOURCE, 1)
                .containsEntry(UnresolvedCall.Reason.DYNAMIC, 1);
        assertThat(data.unparsedFiles())
                .containsExactly(new IntermediateData.UnparsedFile("web/Broken.java", "syntax error"));
        // ③の段階の診断（EQUAL_SPLIT_FALLBACK）は①②の診断に入れない
        assertThat(data.diagnostics())
                .extracting(Diagnostic::kind)
                .containsExactly(DiagnosticKind.PARSE_FAILED, DiagnosticKind.CALL_UNRESOLVED);
        // 按分の結果は、analyze が①②の結果から組み立てた入力のものと同じ
        assertThat(AllocationEngine.create().allocate(data.allocationInput()))
                .isEqualTo(AllocationEngine.create().allocate(analyzeInput(source.runId())));
    }

    @Test
    void unknownFieldsAreIgnoredAndBlankLinesAreSkipped() throws IOException {
        appendLine(
                "types.jsonl",
                head() + "\"fqcn\":\"a.New\",\"relativePath\":\"web/New.java\",\"annotations\":[],"
                        + "\"supertypes\":[],\"isInterface\":false,\"isSpringComponent\":false,\"addedLater\":{\"x\":[1,2]}}");
        appendLine("types.jsonl", "");

        IntermediateData data = store.readIntermediate(source.runDirectory());

        assertThat(data.allocationInput().typeAnnotations())
                .extracting(AllocationInput.TypeAnnotationInput::fqcn)
                .contains("a.New");
    }

    @Test
    void pathsInsideTheDataAreKeptAsValuesOnly() throws IOException {
        // NFR10.10：中間データの中の ../ や絶対パスで、ほかのファイルを開かない（値として持つだけ）
        String outside = temp.resolve("secret.txt").toAbsolutePath().toString().replace('\\', '/');
        appendLine(
                "files.jsonl",
                head() + "\"relativePath\":\"../../" + "etc/passwd\",\"module\":\".\",\"parseStatus\":\"UNPARSED\","
                        + "\"parseFailureReason\":\"x\",\"totals\":{\"code\":1,\"comment\":0,\"blank\":0},"
                        + "\"inMethod\":{\"code\":0,\"comment\":0,\"blank\":0},\"outsideMethod\":{\"code\":1,\"comment\":0,\"blank\":0},"
                        + "\"unattributed\":{\"code\":0,\"comment\":0,\"blank\":0}}");
        appendLine(
                "types.jsonl",
                head() + "\"fqcn\":\"a.Abs\",\"relativePath\":\"" + outside + "\",\"annotations\":[],"
                        + "\"supertypes\":[],\"isInterface\":false,\"isSpringComponent\":false}");

        IntermediateData data = store.readIntermediate(source.runDirectory());

        assertThat(data.unparsedFiles())
                .extracting(IntermediateData.UnparsedFile::relativePath)
                .contains("../../etc/passwd");
        assertThat(temp.resolve("secret.txt")).doesNotExist();
    }

    // ---- 壊れた中間データ（NFR10.9〜NFR10.11。どれも入力の誤りで、メモリを使い切らない） ----

    @Test
    void twoMegabyteLineWithoutNewlineStopsAtTheLimit() throws IOException {
        appendBytes(
                "methods.jsonl",
                "{".concat("\"a\":\"" + "x".repeat(2 * 1024 * 1024)).getBytes(StandardCharsets.UTF_8));

        FsaInputException e = readFails();

        assertThat(e.problems()).singleElement().satisfies(p -> {
            assertThat(p.file()).isEqualTo(file("methods.jsonl"));
            assertThat(p.line()).isEqualTo(4);
            assertThat(p.reason()).contains("1 MB");
        });
    }

    @Test
    void lineJustOverOneMegabyteIsRejected() throws IOException {
        String padding = "x".repeat(BoundedLineReader.MAX_LINE_BYTES);
        appendLine("reach.jsonl", head() + "\"pad\":\"" + padding + "\"}");

        assertThat(readFails().problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("1 MB"));
    }

    @Test
    void deepNestingIsRejected() throws IOException {
        appendLine("types.jsonl", head() + "\"deep\":" + "[".repeat(200) + "]".repeat(200) + "}");

        assertThat(readFails().problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("JSON として読めません"));
    }

    @Test
    void typeDesignationsAreNotObjects() throws IOException {
        // 多態の型の指定（["型の名前", {...}] の形）は読まない（決まった項目のオブジェクトだけを読む。NFR10.1）
        appendLine("types.jsonl", "[\"java.lang.ProcessBuilder\",{\"command\":\"x\"}]");

        assertThat(readFails().problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("オブジェクトではありません"));
    }

    @Test
    void duplicateKeysAndTrailingTokensAreRejected() throws IOException {
        appendLine("types.jsonl", head() + "\"fqcn\":\"a.X\",\"fqcn\":\"a.Y\"}");
        appendLine(
                "types.jsonl",
                head() + "\"fqcn\":\"a.Z\",\"relativePath\":\"z\",\"annotations\":[],\"supertypes\":[],"
                        + "\"isInterface\":false,\"isSpringComponent\":false} {\"more\":1}");

        List<InputProblem> problems = readFails().problems();

        assertThat(problems).hasSize(2);
        assertThat(problems.get(0).reason()).contains("JSON として読めません");
        assertThat(problems.get(1).reason()).contains("余分な字句");
        assertThat(problems.get(1).line()).isEqualTo(problems.get(0).line() + 1);
    }

    @Test
    void utf16IsRejected() throws IOException {
        appendBytes("types.jsonl", (head() + "\"fqcn\":\"a.X\"}\n").getBytes(StandardCharsets.UTF_16));

        assertThat(readFails().problems())
                .isNotEmpty()
                .allSatisfy(p -> assertThat(p.file()).isEqualTo(file("types.jsonl")));
    }

    @Test
    void unknownEnumNegativeCountsAndUnknownFeaturesAreRejected() throws IOException {
        appendLine(
                "reach.jsonl",
                head() + "\"featureId\":\"PLACE\",\"signature\":\"a.web.Ctl#x()\",\"reachKind\":\"TELEPATHY\","
                        + "\"callCount\":0,\"shortestPath\":[\"a.web.Ctl#x()\"]}");
        appendLine(
                "reach.jsonl",
                head() + "\"featureId\":\"PLACE\",\"signature\":\"a.web.Ctl#y()\",\"reachKind\":\"DIRECT\","
                        + "\"callCount\":-1,\"shortestPath\":[\"a.web.Ctl#y()\"]}");
        appendLine(
                "reach.jsonl",
                head() + "\"featureId\":\"NOBODY\",\"signature\":\"a.web.Ctl#z()\",\"reachKind\":\"DIRECT\","
                        + "\"callCount\":1,\"shortestPath\":[\"a.web.Ctl#z()\"]}");
        appendLine(
                "files.jsonl",
                head() + "\"relativePath\":\"q\",\"module\":\".\",\"parseStatus\":\"PARSED\","
                        + "\"parseFailureReason\":null,\"totals\":{\"code\":1,\"comment\":0,\"blank\":-3},"
                        + "\"inMethod\":{\"code\":0,\"comment\":0,\"blank\":0},\"outsideMethod\":{\"code\":1,\"comment\":0,\"blank\":0},"
                        + "\"unattributed\":{\"code\":0,\"comment\":0,\"blank\":0}}");

        List<InputProblem> problems = readFails().problems();

        assertThat(problems)
                .extracting(InputProblem::reason)
                .anySatisfy(r -> assertThat(r).contains("TELEPATHY", "知らない値"))
                .anySatisfy(r -> assertThat(r).contains("負の数"))
                .anySatisfy(r -> assertThat(r).contains("NOBODY"));
        assertThat(problems).allSatisfy(p -> {
            assertThat(p.line()).isNotNull();
            assertThat(p.fix()).contains("analyze");
        });
    }

    @Test
    void brokenSignaturesAndMethodsOfUnknownFilesAreRejected() throws IOException {
        appendLine(
                "methods.jsonl",
                head() + "\"signature\":\"no-hash\",\"relativePath\":\"web/Ctl.java\",\"startLine\":1,"
                        + "\"endLine\":1,\"implicitRole\":\"NORMAL\",\"inMethod\":{\"code\":1,\"comment\":0,\"blank\":0},\"annotations\":[]}");
        appendLine(
                "methods.jsonl",
                head() + "\"signature\":\"a.Q#q()\",\"relativePath\":\"nowhere.java\",\"startLine\":1,"
                        + "\"endLine\":1,\"implicitRole\":\"NORMAL\",\"inMethod\":{\"code\":1,\"comment\":0,\"blank\":0},\"annotations\":[]}");

        assertThat(readFails().problems())
                .extracting(InputProblem::reason)
                .anySatisfy(r -> assertThat(r).contains("シグネチャ"))
                .anySatisfy(r -> assertThat(r).contains("files.jsonl にない"));
    }

    /** 中間データのファイルの、指定した文字列を含む行だけを置き換える。 */
    private void rewriteLine(String name, String marker, String from, String to) throws IOException {
        List<String> lines = Files.readAllLines(file(name), StandardCharsets.UTF_8);
        List<String> rewritten = new ArrayList<>();
        int changed = 0;
        for (String line : lines) {
            if (line.contains(marker) && line.contains(from)) {
                rewritten.add(line.replace(from, to));
                changed++;
            } else {
                rewritten.add(line);
            }
        }
        assertThat(changed).as(name + " の " + marker + " の行").isEqualTo(1);
        Files.write(file(name), rewritten, StandardCharsets.UTF_8);
    }

    private static int lineOf(Path file, String marker) throws IOException {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(marker)) {
                return i + 1;
            }
        }
        throw new AssertionError(marker + " の行がありません");
    }

    @Test
    void methodInMethodThatDoesNotAddUpToTheFileIsAnInputErrorOnTheFileLine() throws IOException {
        // 按分と出力のコードのレビューの R-02：壊れた中間データを按分の不整合（終了コード 2）と読ませない
        rewriteLine(
                "methods.jsonl", "a.web.TextUtil#format()", "\"inMethod\":{\"code\":2", "\"inMethod\":{\"code\":50");

        List<InputProblem> problems = readFails().problems();

        assertThat(problems).singleElement().satisfies(p -> {
            assertThat(p.file()).isEqualTo(file("files.jsonl"));
            assertThat(p.line()).isEqualTo(lineOf(file("files.jsonl"), "web/TextUtil.java"));
            assertThat(p.item()).isEqualTo("inMethod");
            assertThat(p.reason())
                    .contains("web/TextUtil.java", "code 2・comment 0・blank 0", "code 50・comment 0・blank 0");
        });
    }

    @Test
    void fileWithoutMethodsMustHaveNoLinesInMethods() throws IOException {
        rewriteLine("files.jsonl", "web/Broken.java", "\"inMethod\":{\"code\":0", "\"inMethod\":{\"code\":1");
        rewriteLine("files.jsonl", "web/Broken.java", "\"totals\":{\"code\":3", "\"totals\":{\"code\":4");

        assertThat(readFails().problems()).singleElement().satisfies(p -> {
            assertThat(p.item()).isEqualTo("inMethod");
            assertThat(p.reason()).contains("web/Broken.java", "code 0・comment 0・blank 0");
        });
    }

    @Test
    void brokenFileLineDoesNotCascadeToItsMethods() throws IOException {
        // 按分と出力のコードのレビューの R-01：files.jsonl の1行の誤りから、同じファイルのメソッドの誤りが連鎖して出ない
        rewriteLine("files.jsonl", "web/Ctl.java", "\"totals\":{\"code\":8", "\"totals\":{\"code\":80");

        List<InputProblem> problems = readFails().problems();

        assertThat(problems).singleElement().satisfies(p -> {
            assertThat(p.file()).isEqualTo(file("files.jsonl"));
            assertThat(p.item()).isEqualTo("totals");
        });
    }

    @Test
    void atMostTwentyProblemsAreShown() throws IOException {
        for (int i = 0; i < 25; i++) {
            appendLine("types.jsonl", "not json " + i);
        }

        FsaInputException e = readFails();

        assertThat(e.problems()).hasSize(FsaInputException.MAX_REPORTED_PROBLEMS);
        assertThat(e.omittedCount()).isEqualTo(5);
    }

    @Test
    void missingRunJsonMeansTheWriteStoppedHalfway() throws IOException {
        Files.delete(file("run.json"));

        assertThat(readFails()).satisfies(e -> {
            assertThat(e.item()).isEqualTo("--run-dir");
            assertThat(e.reason()).contains("run.json", "途中で止まった");
        });
    }

    @Test
    void missingJsonlFileIsAnInputError() throws IOException {
        Files.delete(file("reach.jsonl"));

        assertThat(readFails().problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("ありません"));
    }

    @Test
    void notARunDirectoryIsAnInputError() {
        assertThatThrownBy(() -> store.readIntermediate(temp.resolve("nothing")))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.item()).isEqualTo("--run-dir"));
    }

    @Test
    void differentMajorSchemaVersionIsASchemaMismatch() throws IOException {
        String text = Files.readString(file("run.json"))
                .replace("\"schemaVersion\" : \"1.0\"", "\"schemaVersion\" : \"2.0\"");
        assertThat(text).contains("\"2.0\"");
        Files.writeString(file("run.json"), text);

        assertThatThrownBy(() -> store.readIntermediate(source.runDirectory()))
                .isInstanceOf(FsaSchemaMismatchException.class)
                .hasMessageContaining("2.0");
    }

    @Test
    void minorSchemaVersionIsReadAndBrokenRunJsonIsAnInputError() throws IOException {
        String original = Files.readString(file("run.json"));
        Files.writeString(
                file("run.json"), original.replace("\"schemaVersion\" : \"1.0\"", "\"schemaVersion\" : \"1.7\""));
        assertThat(store.readIntermediate(source.runDirectory()).run().runId()).isEqualTo(source.runId());

        Files.writeString(
                file("run.json"), original.replace("\"allocation\" : \"EQUAL_REACH\"", "\"allocation\" : \"RANDOM\""));
        assertThat(readFails().problems()).singleElement().satisfies(p -> {
            assertThat(p.file()).isEqualTo(file("run.json"));
            assertThat(p.reason()).contains("RANDOM");
        });

        Files.writeString(file("run.json"), original + "{}");
        assertThat(readFails().problems())
                .singleElement()
                .satisfies(p -> assertThat(p.reason()).contains("余分な字句"));
    }

    // ---- 写し（BR6.1） ----

    @Test
    void copyRewritesOnlyTheRunIdAndKeepsStageOneAndTwoDiagnostics() throws IOException {
        IntermediateData data = store.readIntermediate(source.runDirectory());
        EffectiveSettings reportSettings = new EffectiveSettings(
                EffectiveSettings.Command.REPORT,
                null,
                null,
                temp.resolve("out"),
                AllocationMode.CALL_COUNT,
                "2.0",
                "ja",
                Map.of("allocation", EffectiveSettings.ValueSource.ARGUMENT),
                null,
                null,
                EffectiveSettings.DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
        Run report = store.createRun(reportSettings, source.runId());

        store.writeIntermediateFrom(report, data, List.of());

        Path copied = report.runDirectory().resolve("intermediate");
        for (String name : List.of(
                "features.jsonl",
                "files.jsonl",
                "types.jsonl",
                "methods.jsonl",
                "callsites.jsonl",
                "unresolved.jsonl",
                "reach.jsonl")) {
            String original = Files.readString(file(name));
            assertThat(Files.readString(copied.resolve(name)))
                    .as(name)
                    .isEqualTo(original.replace(source.runId(), report.runId()));
        }
        assertThat(Files.readString(copied.resolve("platform-rules.jsonl"))).isEmpty();
        List<String> diagnostics =
                Files.readString(copied.resolve("diagnostics.jsonl")).lines().toList();
        assertThat(diagnostics)
                .hasSize(2)
                .allSatisfy(l -> assertThat(l).contains(report.runId()).doesNotContain("EQUAL_SPLIT_FALLBACK"));

        IntermediateData again = store.readIntermediate(report.runDirectory());
        assertThat(again.run().sourceRunId()).isEqualTo(source.runId());
        assertThat(again.entrypointDefinitionDigest()).isEqualTo(data.entrypointDefinitionDigest());
        assertThat(again.run().settings().allocationMode()).isEqualTo(AllocationMode.CALL_COUNT);
        assertThat(again.run().settings().sourceOfEachValue())
                .containsEntry("allocation", EffectiveSettings.ValueSource.ARGUMENT);
        assertThat(again.allocationInput().platformRules()).isEmpty();
    }

    // ---- 上限つきの行の読み込み ----

    @Test
    void lineReaderSplitsOnLfDropsCrAndCountsLines() throws Exception {
        BoundedLineReader reader =
                new BoundedLineReader(new ByteArrayInputStream("a\r\nbb\n\nccc".getBytes(StandardCharsets.UTF_8)), 3);

        assertThat(new String(reader.next(), StandardCharsets.UTF_8)).isEqualTo("a");
        assertThat(new String(reader.next(), StandardCharsets.UTF_8)).isEqualTo("bb");
        assertThat(reader.next()).isEmpty();
        assertThat(new String(reader.next(), StandardCharsets.UTF_8)).isEqualTo("ccc");
        assertThat(reader.lineNumber()).isEqualTo(4);
        assertThat(reader.next()).isNull();
        assertThatThrownBy(() -> new BoundedLineReader(
                                new ByteArrayInputStream("abcd\n".getBytes(StandardCharsets.UTF_8)), 3)
                        .next())
                .isInstanceOf(BoundedLineReader.LineTooLongException.class);
        assertThatThrownBy(() -> new BoundedLineReader(
                                new ByteArrayInputStream("abcd".getBytes(StandardCharsets.UTF_8)), 3)
                        .next())
                .isInstanceOf(BoundedLineReader.LineTooLongException.class);
    }
}
