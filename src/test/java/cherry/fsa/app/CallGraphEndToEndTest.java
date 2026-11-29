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

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.callgraph.ClasspathSpec;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.callgraph.UnresolvedCall.Reason;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ReachKind;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.reach.FeatureReach;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.scan.ScanRequest;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.testing.TestJars;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 到達解析のフィクスチャ（{@code fixtures/callgraph/}）で、到達・未到達・最短経路・未解決を確かめる end-to-end のテスト（functional-spec.md 6、FR3.1〜FR3.11、NFR3.1）。
 *
 * <p>各フィクスチャはツールを起動して analyze を通し（終了コード 0・総量の整合 OK）、さらに部品を同じ順につないで、到達の結果を細かく確かめる（中間データの出力はここでは確かめない）。
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(60)
class CallGraphEndToEndTest {

    @TempDir
    Path temp;

    /** 部品をつないだ結果。 */
    private record Analysis(StructureResult structure, CallGraph graph, ReachResult reach) {

        Optional<FeatureReach> reach(String featureId, String signature) {
            return reach.reaches().stream()
                    .filter(r -> r.featureId().equals(featureId)
                            && r.signature().text().equals(signature))
                    .findFirst();
        }

        List<String> reached(String featureId) {
            return reach.reaches().stream()
                    .filter(r -> r.featureId().equals(featureId))
                    .map(r -> r.signature().text())
                    .toList();
        }

        List<String> path(String featureId, String signature) {
            return reach(featureId, signature).orElseThrow().shortestPath().stream()
                    .map(MethodSignature::text)
                    .toList();
        }

        List<String> unreached() {
            return reach.unreachedMethods().stream().map(MethodSignature::text).toList();
        }
    }

    private Path copy(String name) throws IOException, URISyntaxException {
        Path fixture = Path.of(CallGraphEndToEndTest.class
                .getResource("/fixtures/callgraph/" + name)
                .toURI());
        Path project = temp.resolve(name);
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
        return project;
    }

    private static Analysis analyze(Path project, List<Path> jars) {
        List<FeatureDefinition> features =
                DefinitionLoader.create().loadEntrypoints(project.resolve("entrypoints.yaml"));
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
        CallGraph graph = CallGraphBuilder.create(List.of()).build(structure, new ClasspathSpec(jars));
        ReachResult reach = ReachabilityAnalyzer.create().analyze(graph, structure, features);
        return new Analysis(structure, graph, reach);
    }

    private int cli(Path project, String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                project.toString(),
                "--entrypoints",
                project.resolve("entrypoints.yaml").toString(),
                "--output-dir",
                temp.resolve("out-" + project.getFileName()).toString()));
        args.addAll(List.of(extra));
        return FsaApplication.run(args.toArray(String[]::new));
    }

    @Test
    void callsAcrossModulesAreFollowed(CapturedOutput output) throws Exception {
        Path project = copy("multi-module");

        Analysis analysis = analyze(project, List.of());

        // FR3.1：モジュール web の Controller からモジュール core の Service へ
        assertThat(analysis.reach("ORDER", "com.example.core.OrderService#place()"))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.DIRECT));
        assertThat(analysis.path("ORDER", "com.example.core.OrderService#audit()"))
                .containsExactly(
                        "com.example.web.OrderController#order()",
                        "com.example.core.OrderService#place()",
                        "com.example.core.OrderService#audit()");
        assertThat(analysis.unreached()).containsExactly("com.example.core.OrderService#unused()");
        assertThat(cli(project)).isZero();
        assertThat(output.getOut()).contains("総量の整合 OK、未解決の呼び出し 0 件");
    }

    @Test
    void cyclesTerminateAndEachMethodIsReachedOnce() throws Exception {
        Analysis analysis = analyze(copy("cycle"), List.of());

        assertThat(analysis.reached("CYCLE"))
                .containsExactly(
                        "com.example.cycle.Cycle#ping(int)",
                        "com.example.cycle.Cycle#pong(int)",
                        "com.example.cycle.Cycle#start()");
        assertThat(analysis.reach("CYCLE", "com.example.cycle.Cycle#ping(int)"))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(2));
    }

    @Test
    void eachCallSiteIsRecordedWithItsLine() throws Exception {
        Path project = copy("call-sites");
        List<String> lines =
                Files.readAllLines(project.resolve("src/main/java/com/example/calls/X.java"), StandardCharsets.UTF_8);
        List<Integer> expectedLines = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).strip().equals("y();")) {
                expectedLines.add(i + 1);
            }
        }

        Analysis analysis = analyze(project, List.of());

        // FR3.2：X の中の y() の呼び出しは2件、行つき。呼び出し回数は 2
        assertThat(analysis.graph().callSites()).extracting(CallSite::line).containsExactlyElementsOf(expectedLines);
        assertThat(analysis.reach("CALLS", "com.example.calls.X#y()"))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(2));
    }

    @Test
    void lambdasReferencesAndInitializersBelongToTheirCallers() throws Exception {
        Path project = copy("lambda-ref-init");

        Analysis analysis = analyze(project, List.of());

        // FR3.3：ラムダ・メソッド参照・無名クラスの中は囲むメソッドから
        assertThat(analysis.reached("RUN"))
                .contains(
                        "com.example.lambda.Service#handle(java.lang.String)",
                        "com.example.lambda.Batch#process(java.lang.String)",
                        "com.example.lambda.Service#finish()");
        // 初期化と初期化ブロックは各コンストラクタ（this(...) で渡すものを除く）から、static の初期化は <clinit> から
        assertThat(analysis.path("CREATE", "com.example.lambda.Helper#prepare()"))
                .containsExactly(
                        "com.example.lambda.Batch#<init>(com.example.lambda.Service)",
                        "com.example.lambda.Helper#prepare()");
        assertThat(analysis.path("CREATE", "com.example.lambda.Registry#boot()"))
                .containsExactly(
                        "com.example.lambda.Batch#<init>(com.example.lambda.Service)",
                        "com.example.lambda.Batch#<clinit>()",
                        "com.example.lambda.Registry#boot()");
        assertThat(analysis.graph().callSites())
                .filteredOn(c -> c.callee().text().equals("com.example.lambda.Helper#prepare()"))
                .extracting(c -> c.caller().text())
                .containsExactly("com.example.lambda.Batch#<init>(com.example.lambda.Service)");
        assertThat(analysis.graph().unresolved()).isEmpty();
        assertThat(cli(project)).isZero();
    }

    @Test
    void interfaceAndParentCallsReachAllImplementations() throws Exception {
        Analysis analysis = analyze(copy("dispatch"), List.of());

        String p = "com.example.dispatch.";
        // FR3.4：2つの実装に到達し、呼び出し箇所に呼び出し先の数（2つの実装と宣言で 3）を記録する
        assertThat(analysis.reached("CHECKOUT"))
                .contains(
                        p + "CardPayment#pay(int)",
                        p + "BankPayment#pay(int)",
                        p + "PaymentService#name()",
                        p + "BankPayment#name()",
                        p + "OrderService#place()",
                        p + "SpecialOrderService#place()",
                        p + "OrderService#fix()",
                        p + "OrderService#util()",
                        p + "OrderService#secret()",
                        p + "OrderHandler#handle(" + p + "Order)",
                        p + "BaseGreeter#greet()")
                .doesNotContain(p + "SpecialOrderService#fixAgain()");
        // implicit-close-abstract FR2：抽象メソッドの宣言（PaymentService#pay(int)）も呼び出し先に入り、数は宣言を含めた 3
        assertThat(analysis.graph().callSites())
                .filteredOn(c -> c.callee().name().equals("pay"))
                .extracting(CallSite::dispatchTargetCount)
                .containsExactly(3, 3, 3);
        assertThat(analysis.graph().callSites())
                .filteredOn(c ->
                        c.callee().name().equals("fix") || c.callee().name().equals("secret"))
                .extracting(CallSite::dispatchTargetCount)
                .containsOnly(1);
        assertThat(analysis.graph().unresolved()).isEmpty();
    }

    @Test
    void constructorChainsReachParentsButNotObject() throws Exception {
        Analysis analysis = analyze(copy("constructors"), List.of());

        String p = "com.example.ctor.";
        assertThat(analysis.reached("MAKE"))
                .contains(
                        p + "Child#<init>()",
                        p + "Child#<init>(int)",
                        p + "Base#<init>()",
                        p + "Base#init()",
                        p + "Leaf#<init>()",
                        p + "Plain#<init>()");
        // 合成の Auto#<init>() から親の Base#<init>() へ（書かれていない super()）
        assertThat(analysis.graph().callSites())
                .extracting(c -> c.caller().text() + " -> " + c.callee().text())
                .contains(p + "Auto#<init>() -> " + p + "Base#<init>()", p + "Leaf#<init>() -> " + p + "Base#<init>()")
                .noneMatch(edge -> edge.contains("java.lang.Object"));
        // Q3：親が Object の暗黙の super() は記録しない（未解決にもしない）
        assertThat(analysis.graph().unresolved()).isEmpty();
    }

    @Test
    void compactConstructorsOfRecordsBelongToTheFeature() throws Exception {
        Path project = copy("record-constructors");

        Analysis analysis = analyze(project, List.of());

        String p = "com.example.recctor.";
        // record-ctor-edges FR4.4：new から compact constructor へ辿り、compact constructor とその中から呼ぶメソッドの行が機能に入る
        for (String method : List.of(
                p + "Money#<init>(java.lang.String,long)",
                p + "Validate#nonNegative(long)",
                p + "Unit#<init>(java.lang.String,int,boolean)",
                p + "Validate#notBlank(java.lang.String)",
                p + "Bag#<init>(java.util.List,java.lang.Object," + p + "Holder$Tag,int[],java.lang.String[])",
                p + "Validate#notEmpty(java.util.List)",
                p + "Outer$Inner#<init>(java.lang.String,int)",
                p + "Validate#notBlankInner(java.lang.String)")) {
            assertThat(analysis.reach("MAKE", method))
                    .as(method)
                    .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.DIRECT));
        }
        assertThat(analysis.path("MAKE", p + "Validate#nonNegative(long)"))
                .containsExactly(
                        p + "Factory#make()",
                        p + "Factory#money()",
                        p + "Money#<init>(java.lang.String,long)",
                        p + "Validate#nonNegative(long)");
        assertThat(analysis.unreached())
                .doesNotContain(p + "Money#<init>(java.lang.String,long)", p + "Validate#nonNegative(long)");
        assertThat(analysis.graph().unresolved()).isEmpty();
        assertThat(cli(project)).isZero();
    }

    @Test
    void unresolvedCallsAreRecordedWithReasons(CapturedOutput output) throws Exception {
        Path project = copy("unresolved");

        Analysis analysis = analyze(project, List.of());

        // FR3.6：DYNAMIC・NOT_IN_SOURCE・RECEIVER_UNKNOWN。ソースの中の呼び出しは解決する
        assertThat(analysis.graph().unresolved())
                .extracting(UnresolvedCall::reason)
                .containsExactly(
                        Reason.DYNAMIC,
                        Reason.DYNAMIC,
                        Reason.NOT_IN_SOURCE,
                        Reason.NOT_IN_SOURCE,
                        Reason.RECEIVER_UNKNOWN);
        assertThat(analysis.reached("DYN")).contains("com.example.unresolved.Dyn#local()");
        assertThat(cli(project)).isZero();
        assertThat(output.getOut()).contains("未解決の呼び出し 5 件");
    }

    @Test
    void implicitLinksAndUnreachedClasses() throws Exception {
        Path project = copy("implicit");

        Analysis analysis = analyze(project, List.of());

        String p = "com.example.implicit.";
        // FR3.7・FR3.8：呼び出し元のない DI コンストラクタと getter は、同じクラスに到達した機能へ紐づく
        assertThat(analysis.reach("ORDER", p + "OrderService#<init>(" + p + "OrderRepository)"))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        assertThat(analysis.reach("ORDER", p + "OrderService#getName()"))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        assertThat(analysis.reach("ORDER", p + "OrderController#<init>(" + p + "OrderService)"))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        // どの機能も到達しないクラスの getter は未到達
        assertThat(analysis.unreached()).containsExactly(p + "Report#getTitle()");
        assertThat(cli(project)).isZero();
    }

    @Test
    void shortestPathsAreDeterminedUniquely() throws Exception {
        Analysis analysis = analyze(copy("paths"), List.of());

        String p = "com.example.paths.";
        // FR3.10：E → A → C と E → B → C なら E → A → C
        assertThat(analysis.path("PATHS", p + "C#c()")).containsExactly(p + "Entry#e()", p + "A#a()", p + "C#c()");
        // BR3.4：E → X#m → X#<clinit>() → Y#n（距離 3）
        assertThat(analysis.path("PATHS", p + "Y#n()"))
                .containsExactly(p + "Entry#e()", p + "X#m()", p + "X#<clinit>()", p + "Y#n()");
        // BR7.2：紐づけた getter は、同じクラスの最小の距離のメソッドの次
        assertThat(analysis.path("PATHS", p + "Holder#getValue()"))
                .containsExactly(p + "Entry#e()", p + "Holder#use()", p + "Holder#getValue()");
        // FR3.9：起点でもあり呼ばれもするメソッドは ENTRY_POINT
        assertThat(analysis.reach("BOTH", p + "C#c()")).hasValueSatisfying(r -> {
            assertThat(r.reachKind()).isEqualTo(ReachKind.ENTRY_POINT);
            assertThat(r.shortestPath()).extracting(MethodSignature::text).containsExactly(p + "C#c()");
            assertThat(r.callCount()).isEqualTo(2);
        });
    }

    @Test
    void dependencyJarsReduceUnresolvedCalls(CapturedOutput output) throws Exception {
        Path project = copy("classpath");
        Path jar = TestJars.compileToJar(
                temp.resolve("work"),
                temp.resolve("libs/bank.jar"),
                Map.of(
                        "org/lib/Money.java",
                        "package org.lib;\npublic class Money {}\n",
                        "org/lib/Bank.java",
                        "package org.lib;\npublic class Bank { public Money withdraw() { return new Money(); } }\n"));

        Analysis without = analyze(project, List.of());
        Analysis with = analyze(project, List.of(jar));

        // FR3.11：JAR を指定すると呼び出し先が1つに決まり、未解決が減る
        assertThat(without.graph().unresolved()).hasSize(2);
        assertThat(with.graph().unresolved()).isEmpty();
        assertThat(with.reached("CLOSE")).contains("com.example.ledger.Ledger#record(org.lib.Money)");
        assertThat(cli(project, "--classpath", temp.resolve("libs").toString())).isZero();
        assertThat(output.getOut()).contains("未解決の呼び出し 0 件");
    }

    @Test
    void sameInputGivesTheSameResults() throws Exception {
        Path project = copy("dispatch");

        Analysis first = analyze(project, List.of());
        Analysis second = analyze(project, List.of());

        // NFR3.1：グラフ（呼び出し箇所・未解決）と到達（最短経路を含む）が同じ
        assertThat(second.graph()).isEqualTo(first.graph());
        assertThat(second.reach()).isEqualTo(first.reach());
    }
}
