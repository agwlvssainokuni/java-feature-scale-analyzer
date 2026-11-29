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
package cherry.fsa.callgraph;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import cherry.fsa.callgraph.UnresolvedCall.Reason;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.structure.StructureResult;
import com.github.javaparser.ast.Node;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 構文木の SymbolResolver を要る形の呼び出しの解決を確かめる、再発を防ぐテスト（symbol-resolver-fix FR1.1・FR1.4・FR2.1〜FR2.3）。
 *
 * <p>直す前は、record の暗黙の読み出し・compact constructor の成分・ラムダや stream を引数にする呼び出しの解決が {@code IllegalStateException: Symbol
 * resolution not configured} で失敗し、RESOLVER_ERROR になって辺が欠けていた。
 */
class RecordAndLambdaResolutionTest {

    private static final String P = "com.example.records.";

    @TempDir
    Path temp;

    /** フィクスチャ {@code fixtures/callgraph/records} のソースを読み、構造の解析をする。 */
    private StructureResult records() throws IOException, URISyntaxException {
        Path fixture = Path.of(RecordAndLambdaResolutionTest.class
                .getResource("/fixtures/callgraph/records/src/main/java")
                .toURI());
        Sources sources = new Sources(temp.resolve("records"));
        try (Stream<Path> paths = Files.walk(fixture)) {
            for (Path file :
                    paths.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                String relativePath = fixture.relativize(file).toString().replace('\\', '/');
                sources.add(relativePath, Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return sources.analyze();
    }

    private static CallGraph build(StructureResult structure) {
        return CallGraphBuilder.create(List.of()).build(structure, ClasspathSpec.empty());
    }

    /** {@code 呼び出し元 -> 呼び出し先} の並び（FQCN を短くしたもの）。 */
    private static List<String> edges(CallGraph graph) {
        return graph.callSites().stream()
                .map(c -> (c.caller().text() + " -> " + c.callee().text()).replace(P, ""))
                .toList();
    }

    @Test
    void recordAccessorsAndLambdasAreNotResolverErrors() throws Exception {
        CallGraph graph = build(records());

        // FR2.1：record の読み出し・ラムダ・stream を含む呼び出しが、すべて解決される（ソースのメソッドへの辺か外部の呼び出し）
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .isEmpty();
        assertThat(graph.unresolved()).extracting(UnresolvedCall::reason).doesNotContain(Reason.RESOLVER_ERROR);
    }

    @Test
    void compactConstructorComponentReferencesAreResolved() throws Exception {
        CallGraph graph = build(records());

        // FR2.1：compact constructor の中で成分 quantity を引数にするソースのメソッドの呼び出し
        assertThat(edges(graph)).contains("Line#<init>(java.lang.String,int) -> Checks#positive(int)");
        // 成分 id を引数にする JDK の呼び出し（Objects.requireNonNull）は外部の呼び出しで、未解決にしない
        assertThat(graph.unresolved())
                .filteredOn(u -> u.caller().text().equals(P + "Line#<init>(java.lang.String,int)"))
                .extracting(u -> u.reason() + " " + u.expressionText())
                .isEmpty();
    }

    @Test
    void callsWithRecordAccessorArgumentsHaveEdges() throws Exception {
        CallGraph graph = build(records());

        // FR2.1：record の読み出しを引数にするソースのメソッドの呼び出し（record の外から・record の中から）
        assertThat(edges(graph))
                .contains(
                        "OrderService#place(Line) -> OrderService#audit(java.lang.String)",
                        "Line#label() -> Checks#label(java.lang.String)",
                        "OrderService#place(Line) -> Line#label()");
    }

    @Test
    void callsInsideNestedTypesAreResolved() throws Exception {
        CallGraph graph = build(records());

        // FR2.1：入れ子の型の作成と、入れ子の型の中の呼び出し
        assertThat(edges(graph))
                .contains(
                        "OrderService#place(Line) -> Order$Summary#<init>()",
                        "OrderService#place(Line) -> Order$Summary#describe(Line)",
                        "Order$Summary#describe(Line) -> Checks#label(java.lang.String)");
        assertThat(graph.unresolved())
                .filteredOn(u -> u.caller().declaringType().equals(P + "Order$Summary"))
                .isEmpty();
    }

    @Test
    void jdkCallsWithLambdasAndStreamsAreExternalCalls() throws Exception {
        CallGraph graph = build(records());

        // FR2.1：ラムダの中のソースのメソッドの呼び出しに辺ができ、forEach・stream・map・filter・collect は外部の呼び出しに数える
        assertThat(edges(graph))
                .contains(
                        "OrderService#ids() -> Order#lines()",
                        "OrderService#ids() -> OrderService#audit(java.lang.String)");
        assertThat(graph.unresolved())
                .filteredOn(u -> u.relativePath().endsWith("OrderService.java"))
                .isEmpty();
        assertThat(graph.externalCallCount()).isGreaterThanOrEqualTo(10);
    }

    @Test
    void repeatedAnalysesGiveTheSameGraphAndLeaveNoResolverOnTheTrees() throws Exception {
        StructureResult structure = records();
        StructureResult other = new Sources(temp.resolve("other"))
                .add(
                        "q/Other.java",
                        "package q;\npublic record Other(String name) {\n    String n() { return name(); }\n}\n")
                .analyze();

        CallGraph first = build(structure);
        CallGraph between = build(other);
        CallGraph second = build(structure);

        // FR2.3：2回続けて解析しても同じで、間に別の入力を解析しても混ざらない
        assertThat(second).isEqualTo(first);
        assertThat(between.unresolved()).isEmpty();
        // FR1.1：呼び出しグラフを作り終えたら、構文木に付けた SymbolResolver を外している
        for (StructureResult s : List.of(structure, other)) {
            for (String path : s.parsed().relativePaths()) {
                assertThat(s.parsed().compilationUnit(path).orElseThrow().containsData(Node.SYMBOL_RESOLVER_KEY))
                        .as(path)
                        .isFalse();
            }
        }
    }

    @Test
    void failuresInsideResolutionAreResolverErrorsNotInternalErrors() throws Exception {
        StructureResult structure =
                new Sources(temp.resolve("broken")).add("p/Use.java", """
                        package p;
                        import org.lib.Broken;
                        public class Use {
                            private Broken broken;
                            void run() {
                                broken.call();
                            }
                        }
                        """).analyze();
        SymbolSolverCallGraphBuilder builder = new SymbolSolverCallGraphBuilder(
                List.of(), new JarInspector(), BrokenTypeSolver::new, ResolutionCache::new);

        // FR1.4：呼び出し先が決まった後の処理（宣言した型を求めるところ）で部品が例外を投げても、内部エラー（終了コード 3）にしない
        CallGraph[] graph = new CallGraph[1];
        assertThatCode(() -> graph[0] = builder.build(structure, ClasspathSpec.empty()))
                .doesNotThrowAnyException();
        assertThat(graph[0].unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly("RESOLVER_ERROR broken.call()");
        // R-01：診断のメッセージに、原因になった例外のクラスの単純名が出る（出力の項目は増やさない）
        assertThat(resolverErrorMessages(graph[0]))
                .containsExactly("RESOLVER_ERROR(IllegalStateException): broken.call()");
    }

    @Test
    void resolverErrorsOnTheRegressionFixtureAreNotCausedByMissingResolverOrNulls() throws Exception {
        CallGraph graph = build(records());

        // R-01：再発を防ぐフィクスチャでは、SymbolResolver の付け忘れ（IllegalStateException「Symbol resolution not configured」）や
        // NullPointerException による RESOLVER_ERROR が1件もない（このツールの不具合を、部品の失敗に見せかけない）
        assertThat(resolverErrorMessages(graph))
                .noneMatch(m -> m.startsWith("RESOLVER_ERROR(IllegalStateException)"))
                .noneMatch(m -> m.startsWith("RESOLVER_ERROR(NullPointerException)"));
        assertThat(graph.diagnostics())
                .extracting(Diagnostic::message)
                .noneMatch(m -> m.contains("Symbol resolution not configured"));
    }

    @Test
    void otherReasonsKeepThePlainMessage() throws Exception {
        StructureResult structure =
                new Sources(temp.resolve("plain")).add("p/Use.java", """
                        package p;
                        public class Use {
                            void run() {
                                missing().call();
                            }
                        }
                        """).analyze();

        CallGraph graph = build(structure);

        // RESOLVER_ERROR 以外の理由のメッセージには、括弧の原因を付けない（今までの形のまま）
        assertThat(graph.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.CALL_UNRESOLVED)
                .extracting(Diagnostic::message)
                .isNotEmpty()
                .filteredOn(m -> !m.startsWith("RESOLVER_ERROR"))
                .isNotEmpty()
                .allMatch(m -> m.matches("^[A-Z_]+: .*"));
    }

    /** 呼び出しの未解決の診断のうち、理由が RESOLVER_ERROR のもののメッセージ。 */
    private static List<String> resolverErrorMessages(CallGraph graph) {
        return graph.diagnostics().stream()
                .filter(d -> d.kind() == DiagnosticKind.CALL_UNRESOLVED)
                .map(Diagnostic::message)
                .filter(m -> m.startsWith("RESOLVER_ERROR"))
                .toList();
    }
}
