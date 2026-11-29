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
package cherry.fsa.app;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.allocation.AllocationShare;
import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.callgraph.ClasspathSpec;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ShareKind;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanRequest;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * フィクスチャに対してツールを起動して実行する end-to-end のテスト（functional-spec.md 6、B1 の完了の条件）。
 *
 * <p>1件ごとにツールを1回起動し、30 秒以内に終わることを確かめる（NFR7.10）。
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(30)
class AnalyzeEndToEndTest {

    private static final String PACKAGE = "com.example.order.";

    @TempDir
    Path temp;

    private Path project;
    private Path entrypoints;
    private Path outputDir;

    @BeforeEach
    void copyFixture() throws IOException, URISyntaxException {
        Path fixture = Path.of(AnalyzeEndToEndTest.class
                .getResource("/fixtures/walking-skeleton")
                .toURI());
        project = temp.resolve("project");
        try (Stream<Path> paths = Files.walk(fixture)) {
            for (Path source : paths.toList()) {
                Path target = project.resolve(fixture.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(source, target);
                }
            }
        }
        entrypoints = project.resolve("entrypoints.yaml");
        outputDir = temp.resolve("out");
    }

    private int analyze(String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                project.toString(),
                "--entrypoints",
                entrypoints.toString(),
                "--output-dir",
                outputDir.toString()));
        args.addAll(List.of(extra));
        return FsaApplication.run(args.toArray(String[]::new));
    }

    private Path onlyRunDirectory() throws IOException {
        try (Stream<Path> runs = Files.list(outputDir)) {
            List<Path> list = runs.toList();
            assertThat(list).hasSize(1);
            return list.getFirst();
        }
    }

    private static Set<String> snapshot(Path root) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            return new LinkedHashSet<>(
                    paths.map(p -> root.relativize(p).toString().replace('\\', '/'))
                            .sorted()
                            .toList());
        }
    }

    @Test
    void reconcilesAndExitsZeroWithExpectedReport(CapturedOutput output) throws IOException {
        int code = analyze();

        assertThat(code).isZero();
        String report = Files.readString(onlyRunDirectory().resolve("report.md"));
        // 全体総量（code/comment/blank）：OrderController 19/17/6、OrderService 25/18/6、OrderLine 2/16/1
        // 各ファイルの先頭のライセンスヘッダー 15 行は、メソッド外のコメント（BR4.3）
        assertThat(report)
                .contains("| code | 46 | 46.00 | 0 | OK |")
                .contains("| comment | 51 | 51.00 | 0 | OK |")
                .contains("| blank | 13 | 13.00 | 0 | OK |")
                .contains("総合の判定：OK");
        // 機能別の規模（validate は2機能に半分ずつ、register は ORDER_PLACE に DIRECT、メソッド外は比率で按分）
        // ヘッダーの 15 行は、OrderService ではメソッドの行数の比 6.5:11.5:4、OrderController では 6:6:4 で
        // ORDER_CANCEL・ORDER_PLACE・UNREACHED に按分され、メソッドのない OrderLine では全行が UNREACHED に入る。
        // u3（BR7.2・FR3.8）：呼び出し元のない OrderController の DI コンストラクタ（INJECT_CONSTRUCTOR）は、同じクラスの place・cancel
        // に到達した2つの機能へ IMPLICIT_CLASS_FALLBACK で紐づくようになった。コンストラクタの行（code 3・blank 1）は2機能に半分ずつ入り、
        // OrderController のヘッダーの按分の比も変わるため、u1 の期待値（ORDER_CANCEL 14.19・ORDER_PLACE 20.78・UNREACHED 11.02 など）から直した
        // u5（BR3.1）：メソッド外の行は code・comment・blank のそれぞれで、その行の種類のメソッドの行の比率で分けるようになった（u1・u3 は3つの和の比率）。
        // OrderController のメソッドの comment は cancel の1行だけなので、ヘッダーのコメント 16 行はすべて ORDER_CANCEL に入り、OrderService の
        // メソッドの comment は validate の1行だけなので、そのメソッド外の comment は2機能に半分ずつ入る。u3 の期待値（ORDER_CANCEL 16.57・14.23・4.39、
        // ORDER_PLACE 23.16・16.86・6.07、UNREACHED 6.27・18.91・2.55）から直した
        assertThat(report)
                // u5（BR5.1）：暗黙の紐づけ（DI コンストラクタの code 3 を2機能で半分ずつ）と到達したメソッドの数の列を足した
                .contains("| ORDER_CANCEL | 16.35 | 25.50 | 4.00 | 4.00 | 10.85 | 1.50 | 3 |")
                .contains("| ORDER_PLACE | 23.49 | 8.50 | 6.00 | 9.00 | 12.99 | 1.50 | 4 |");
        assertThat(report)
                // u5（BR8.3）：PLATFORM は「基盤・共通枠」の節の合計の行に出す
                .contains("## 基盤・共通枠", "| 合計 | 0.00 | 0.00 | 0.00 |")
                .contains("| 未到達（UNREACHED） | 6.17 | 16.00 | 3.00 |")
                .contains("| 未帰属（UNATTRIBUTED） | 0.00 | 1.00 | 0.00 |")
                .contains("| 解析不可（UNPARSED） | 0.00 | 0.00 | 0.00 |");
        assertThat(report.indexOf("## 総量の整合")).isLessThan(report.indexOf("## 機能別の規模"));
        assertThat(output.getErr()).isEmpty();
    }

    @Test
    void standardOutputIsThreeProgressLinesAndSummary(CapturedOutput output) throws IOException {
        analyze();

        List<String> lines = output.getOut().lines().toList();
        Path run = onlyRunDirectory();
        // u4：walking-skeleton のフィクスチャにはビルド定義がないので、ルート直下を1つのモジュールとして扱った旨を要約の次の行に出す
        // （FR1.1 の2つめの受け入れ基準、BR1.4）。
        // u3：呼び出し箇所は new OrderLine(...)（合成の正準コンストラクタ。BR3.4）が増えて 4 件、JDK の呼び出しは外部の呼び出しとして数えるので
        // 未解決は 0 件（BR1.2。u1 では JDK の呼び出し 5 件と new OrderLine の 1 件が NOT_IN_SOURCE だった）
        assertThat(lines)
                .containsExactly(
                        "①規模計測が終わりました（ファイル 3 件、メソッド 6 件）",
                        "②到達解析が終わりました（機能 2 件、呼び出し箇所 4 件）",
                        "③按分と出力が終わりました（総量の整合 OK）",
                        "要約：総量の整合 OK、未解決の呼び出し 0 件、解析不可のファイル 0 件、出力先 " + run,
                        "モジュール：ビルド定義（pom.xml・settings.gradle(.kts)）がないため、ルート直下を1つのモジュールとして扱いました。");
    }

    @Test
    void unreadableFileIsUnparsedAndTheRunContinues(CapturedOutput output) throws IOException {
        // BR5.2・NFR9.4：読めないファイルは解析不可として続ける。読み取りの権限を外せない環境（Windows・root など）では飛ばす
        Path line = project.resolve("src/main/java/com/example/order/OrderLine.java");
        Assumptions.assumeTrue(
                Files.getFileStore(line).supportsFileAttributeView(PosixFileAttributeView.class),
                "POSIX の権限を扱えないファイルシステムのため飛ばす");
        Set<PosixFilePermission> original = Files.getPosixFilePermissions(line);
        Files.setPosixFilePermissions(line, Set.of());
        try {
            Assumptions.assumeFalse(Files.isReadable(line), "権限を外しても読めてしまう環境（root など）のため飛ばす");

            int code = analyze();

            assertThat(code).isZero();
            assertThat(output.getOut()).contains("解析不可のファイル 1 件");
            String report = Files.readString(onlyRunDirectory().resolve("report.md"));
            // OrderLine の 19 行（2/16/1）は全体総量に入らない（行のない分類。totals 0）
            assertThat(report)
                    .contains("| code | 44 | 44.00 | 0 | OK |")
                    .contains("| comment | 35 | 35.00 | 0 | OK |")
                    .contains("| blank | 12 | 12.00 | 0 | OK |")
                    .contains("総合の判定：OK");
        } finally {
            Files.setPosixFilePermissions(line, original);
        }
    }

    @Test
    void componentsAllocateFixtureLinesAsSpecified() {
        // 部品をつないで、どの行がどこへ入ったかを明細で確かめる（WF1 の手順 2〜8）
        List<FeatureDefinition> features = DefinitionLoader.create().loadEntrypoints(entrypoints);
        ScanResult scan = ProjectScanner.create().scan(ScanRequest.of(project));
        Map<String, FileLineProfile> profiles = new HashMap<>();
        for (SourceFile file : scan.sourceFiles()) {
            try {
                profiles.put(
                        file.relativePath(),
                        LineClassifier.create().classify(file, Files.readAllBytes(file.absolutePath())));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }
        Set<MethodSelector> selectors = new LinkedHashSet<>();
        features.forEach(f -> selectors.addAll(f.entrypoints()));
        StructureResult structure = StructureAnalyzer.create().analyze(scan.sourceFiles(), profiles, selectors);
        CallGraph graph = CallGraphBuilder.create(List.of()).build(structure, ClasspathSpec.empty());
        ReachResult reach = ReachabilityAnalyzer.create().analyze(graph, structure, features);
        AllocationResult result = AllocationEngine.create()
                .allocate(new AllocationInput(
                        "e2e",
                        AllocationMode.EQUAL_REACH,
                        features.stream()
                                .map(f -> new AllocationInput.FeatureInput(f.featureId(), f.description()))
                                .toList(),
                        structure.files().stream()
                                .map(f -> new AllocationInput.FileInput(
                                        f.relativePath(),
                                        f.parseStatus(),
                                        profiles.get(f.relativePath()).totals(),
                                        f.sixBucketCounts().outsideMethod(),
                                        f.unattributed()))
                                .toList(),
                        structure.methods().stream()
                                .map(m -> new AllocationInput.MethodInput(
                                        m.signature(),
                                        m.relativePath(),
                                        m.declaringType(),
                                        m.annotations(),
                                        m.implicitRole(),
                                        m.inMethod()))
                                .toList(),
                        reach.reaches().stream()
                                .map(r -> new AllocationInput.ReachInput(
                                        r.featureId(), r.signature(), r.reachKind(), r.callCount()))
                                .toList(),
                        List.of(),
                        List.of()));

        MethodSignature validate =
                new MethodSignature(PACKAGE + "OrderService", "validate", List.of("java.lang.Object"));
        MethodSignature register =
                new MethodSignature(PACKAGE + "OrderService", "register", List.of("java.lang.String"));
        MethodSignature legacy = new MethodSignature(PACKAGE + "OrderService", "legacyExport", List.of());
        MethodSignature constructor =
                new MethodSignature(PACKAGE + "OrderController", "<init>", List.of(PACKAGE + "OrderService"));

        // validate（code 11・comment 1・blank 1）は2機能に半分ずつ
        assertThat(sharesOf(result, validate))
                .hasSize(2)
                .allSatisfy(s -> {
                    assertThat(s.shareKind()).isEqualTo(ShareKind.ALLOCATED);
                    assertThat(s.counts())
                            .isEqualTo(new FractionalCounts(Fraction.of(11, 2), Fraction.of(1, 2), Fraction.of(1, 2)));
                })
                .extracting(s -> s.target().featureId())
                .containsExactlyInAnyOrder("ORDER_PLACE", "ORDER_CANCEL");
        // register は ORDER_PLACE にだけ DIRECT
        assertThat(sharesOf(result, register)).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.feature("ORDER_PLACE"));
            assertThat(s.shareKind()).isEqualTo(ShareKind.DIRECT);
        });
        // legacyExport・OrderLine は UNREACHED
        assertThat(sharesOf(result, legacy))
                .singleElement()
                .satisfies(s -> assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.UNREACHED)));
        // u3（BR7.2・FR3.8）：呼び出し元のない DI コンストラクタは、同じクラスに到達した2機能に IMPLICIT_CLASS_FALLBACK で紐づく
        // （u1 では UNREACHED だった）。紐づけは EQUAL_REACH で半分ずつ
        assertThat(sharesOf(result, constructor))
                .hasSize(2)
                .allSatisfy(s -> assertThat(s.counts())
                        .isEqualTo(new FractionalCounts(Fraction.of(3, 2), Fraction.ZERO, Fraction.of(1, 2))))
                .extracting(s -> s.target().featureId())
                .containsExactlyInAnyOrder("ORDER_PLACE", "ORDER_CANCEL");
        assertThat(result.shares())
                .filteredOn(s -> s.relativePath().endsWith("OrderLine.java"))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.UNREACHED));
                    // code 2・comment 16（ライセンスヘッダー 15 行と Javadoc 1 行）・blank 1
                    assertThat(s.counts()).isEqualTo(FractionalCounts.of(new LineCounts(2, 16, 1)));
                });
        // ファイルの末尾のコメントは UNATTRIBUTED
        assertThat(result.shares())
                .filteredOn(s -> s.target().equals(AllocationTarget.bucket(Bucket.UNATTRIBUTED)))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.relativePath()).endsWith("OrderService.java");
                    assertThat(s.counts()).isEqualTo(FractionalCounts.of(new LineCounts(0, 1, 0)));
                });
        assertThat(result.buckets().get(Bucket.PLATFORM).isZero()).isTrue();
        assertThat(result.buckets().get(Bucket.UNPARSED).isZero()).isTrue();
        // u3（BR1.2）：JDK のメソッドへの呼び出し（Objects.requireNonNull・List.add など）は未解決でなく外部の呼び出しとして数え、
        // new OrderLine(...) は record の合成の正準コンストラクタへの呼び出しになったので、このフィクスチャの未解決は 0 件
        assertThat(graph.unresolved()).isEmpty();
        assertThat(graph.externalCallCount()).isPositive();
        assertThat(result.reconciliation().isOk()).isTrue();
    }

    private static List<AllocationShare> sharesOf(AllocationResult result, MethodSignature signature) {
        return result.shares().stream()
                .filter(s -> signature.equals(s.signature()))
                .toList();
    }

    @Test
    void writesNothingOutsideTheRunDirectory() throws IOException {
        Set<String> before = snapshot(temp);
        Set<String> projectBefore = snapshot(project);

        analyze();

        Path run = onlyRunDirectory();
        String runPrefix = temp.relativize(run).toString().replace('\\', '/');
        Set<String> added = snapshot(temp);
        added.removeAll(before);
        assertThat(added)
                .allSatisfy(p -> assertThat(p.equals("out") || p.startsWith(runPrefix))
                        .as(p)
                        .isTrue());
        assertThat(added).contains(runPrefix + "/report.md");
        assertThat(snapshot(project)).isEqualTo(projectBefore);
    }

    @Test
    void doesNotStartAWebServer() {
        assertThat(FsaApplication.createApplication().getWebApplicationType()).isEqualTo(WebApplicationType.NONE);
        for (String server : List.of(
                "org.apache.catalina.startup.Tomcat",
                "org.eclipse.jetty.server.Server",
                "io.undertow.Undertow",
                "reactor.netty.http.server.HttpServer",
                "org.springframework.boot.web.server.WebServer")) {
            assertThat(isLoadable(server)).as(server).isFalse();
        }
        assertThat(analyze()).isZero();
        assertThat(Thread.getAllStackTraces().keySet())
                .extracting(Thread::getName)
                .noneMatch(n -> n.startsWith("http-") || n.contains("server") || n.contains("acceptor"));
    }

    private static boolean isLoadable(String name) {
        try {
            Class.forName(name, false, AnalyzeEndToEndTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    @Test
    void sameInputGivesSameOutputExceptRunIdLines(CapturedOutput output) throws IOException {
        analyze();
        int firstLength = output.getOut().length();
        analyze();
        String first = output.getOut().substring(0, firstLength);
        String second = output.getOut().substring(firstLength);

        List<Path> runs;
        try (Stream<Path> list = Files.list(outputDir)) {
            runs = list.sorted().toList();
        }
        assertThat(runs).hasSize(2);
        String firstId = runs.get(0).getFileName().toString();
        String secondId = runs.get(1).getFileName().toString();
        assertThat(withoutRunLines(first, firstId, secondId)).isEqualTo(withoutRunLines(second, firstId, secondId));
        assertThat(withoutRunLines(Files.readString(runs.get(0).resolve("report.md")), firstId, secondId))
                .isEqualTo(withoutRunLines(Files.readString(runs.get(1).resolve("report.md")), firstId, secondId));
    }

    /** 実行 ID と開始時刻を含む行を除く。 */
    private static List<String> withoutRunLines(String text, String... runIds) {
        return text.lines()
                .filter(line -> Stream.of(runIds).noneMatch(line::contains))
                .filter(line -> !line.startsWith("- 開始時刻"))
                .toList();
    }

    @Test
    void verboseKeepsStandardOutputAndLogsToStandardErrorOnly(CapturedOutput output) throws IOException {
        analyze();
        int outLength = output.getOut().length();
        int errLength = output.getErr().length();
        analyze("--verbose");

        String plainOut = output.getOut().substring(0, outLength);
        String verboseOut = output.getOut().substring(outLength);
        String verboseErr = output.getErr().substring(errLength);
        List<Path> runs;
        try (Stream<Path> list = Files.list(outputDir)) {
            runs = list.sorted().toList();
        }
        String[] ids = runs.stream().map(p -> p.getFileName().toString()).toArray(String[]::new);
        assertThat(withoutRunLines(verboseOut, ids)).isEqualTo(withoutRunLines(plainOut, ids));
        assertThat(output.getErr().substring(0, errLength)).isEmpty();
        assertThat(verboseErr).contains("DEBUG").contains("cherry.fsa");
        // ログはファイルに書かない（実行のディレクトリには決まった名前の出力だけ。u5 で intermediate/ の中間データと result/ の結果を書くようになった）
        for (Path run : runs) {
            try (Stream<Path> files = Files.list(run)) {
                assertThat(files.map(p -> p.getFileName().toString()).sorted().toList())
                        .containsExactly("intermediate", "report.md", "result");
            }
            try (Stream<Path> files = Files.walk(run)) {
                assertThat(files.map(p -> p.getFileName().toString())).noneMatch(n -> n.endsWith(".log"));
            }
        }
    }

    @Test
    void missingRequiredArgumentExitsOneAndCreatesNothing(CapturedOutput output) {
        int code = FsaApplication.run(
                new String[] {"analyze", "--project-root", project.toString(), "--output-dir", outputDir.toString()});

        assertThat(code).isEqualTo(1);
        assertThat(output.getErr()).contains("必須の引数がありません：--entrypoints");
        assertThat(output.getOut()).isEmpty();
        assertThat(outputDir).doesNotExist();
    }

    @Test
    void yamlWithTagsExitsOne(CapturedOutput output) throws IOException {
        Files.writeString(entrypoints, """
                features:
                  - featureId: !!str ORDER_PLACE
                    entrypoints:
                      - method: com.example.order.OrderController#place
                """);

        int code = analyze();

        assertThat(code).isEqualTo(1);
        assertThat(output.getErr()).contains("入力の誤り：", "型の指定");
        assertThat(outputDir).doesNotExist();
    }
}
