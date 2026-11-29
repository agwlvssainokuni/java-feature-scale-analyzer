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

import cherry.fsa.callgraph.UnresolvedCall.Reason;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.StructureResult;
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
 * record のコンストラクタへの辺を確かめる、再発を防ぐテスト（record-ctor-edges FR1・FR2・FR3.1・FR4.1〜FR4.3・FR4.6〜FR4.8、レビューの指摘 R-01・R-02）。
 *
 * <p>直す前は、compact constructor を持つ record の {@code new R(...)} が JavaParser の暗黙の正準コンストラクタ（{@code CanonicalRecordConstructor}。宣言の位置を持たない）に解決され、
 * ソースのシグネチャに結び付けられずに、辺も未解決も残さず外部の呼び出しに数えられていた。
 */
class RecordConstructorEdgesTest {

    private static final String P = "com.example.recctor.";

    @TempDir
    Path temp;

    /** フィクスチャ {@code fixtures/callgraph/record-constructors} のソースを読み、構造の解析をする。 */
    private StructureResult fixture() throws IOException, URISyntaxException {
        Path fixture = Path.of(RecordConstructorEdgesTest.class
                .getResource("/fixtures/callgraph/record-constructors/src/main/java")
                .toURI());
        Sources sources = new Sources(temp.resolve("record-constructors"));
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

    /** {@code 呼び出し元 -> 呼び出し先} の並び（パッケージ名を除いたもの）。 */
    private static List<String> edges(CallGraph graph) {
        return graph.callSites().stream()
                .map(c -> (c.caller().text() + " -> " + c.callee().text()).replace(P, ""))
                .toList();
    }

    @Test
    void newOfARecordWithACompactConstructorCallsTheCompactConstructor() throws Exception {
        CallGraph graph = build(fixture());

        // FR4.1：new Money(...) から compact constructor への辺。compact constructor の中の呼び出しにも辺がある
        assertThat(edges(graph))
                .contains(
                        "Factory#money() -> Money#<init>(java.lang.String,long)",
                        "Money#<init>(java.lang.String,long) -> Validate#nonNegative(long)");
        // FR1.2：コンストラクタの呼び出しなので、下位の型へ広げない（呼び出し先は 1 つ）
        assertThat(graph.callSites())
                .filteredOn(c -> c.caller().text().equals(P + "Factory#money()"))
                .extracting(CallSite::dispatchTargetCount)
                .containsExactly(1);
    }

    @Test
    void bothFormsOfARecordWithADelegatingConstructorHaveTheirOwnEdges() throws Exception {
        CallGraph graph = build(fixture());

        // FR4.2：MethodUnit の形。正準の形の new は compact constructor、短い形の new は書かれたコンストラクタ、そこから this(...) で compact
        // constructor
        assertThat(edges(graph))
                .contains(
                        "Factory#canonicalUnit() -> Unit#<init>(java.lang.String,int,boolean)",
                        "Factory#shortUnit() -> Unit#<init>(java.lang.String,int)",
                        "Unit#<init>(java.lang.String,int) -> Unit#<init>(java.lang.String,int,boolean)",
                        "Unit#<init>(java.lang.String,int,boolean) -> Validate#notBlank(java.lang.String)");
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#canonicalUnit() -> "))
                .containsExactly("Factory#canonicalUnit() -> Unit#<init>(java.lang.String,int,boolean)");
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#shortUnit() -> "))
                .containsExactly("Factory#shortUnit() -> Unit#<init>(java.lang.String,int)");
    }

    @Test
    void componentsWithGenericsVarargsArraysAndNestedTypesAreNamedLikeTheStructureAnalysis() throws Exception {
        StructureResult structure = fixture();
        CallGraph graph = build(structure);

        // FR4.6・FR1.1：型の消去の後の FQCN、型変数は java.lang.Object、可変長引数は配列、入れ子の型は $ でつなぐ（構造の解析の名前と同じ）。
        // 並びはパッケージ名を除いて比べるので、部品の型 com.example.recctor.Holder$Tag は Holder$Tag と書く
        String bag = "Bag#<init>(java.util.List,java.lang.Object,Holder$Tag,int[],java.lang.String[])";
        assertThat(structure.methods())
                .extracting(m -> m.signature().text())
                .contains(
                        P + "Bag#<init>(java.util.List,java.lang.Object," + P + "Holder$Tag,int[],java.lang.String[])");
        assertThat(edges(graph)).contains("Factory#bag() -> " + bag, bag + " -> Validate#notEmpty(java.util.List)");
    }

    @Test
    void recordsWithoutWrittenConstructorsKeepTheSyntheticConstructor() throws Exception {
        CallGraph graph = build(fixture());

        // FR4.7・FR1.3：コンストラクタを書いていない record の new は、合成の正準コンストラクタへの辺のままで、未解決にならない
        assertThat(edges(graph)).contains("Factory#plain() -> Plain#<init>(java.lang.String,int)");
        assertThat(graph.syntheticMethods())
                .extracting(MethodSignature::text)
                .contains(P + "Plain#<init>(java.lang.String,int)")
                .doesNotContain(P + "Money#<init>(java.lang.String,long)");
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .isEmpty();
    }

    @Test
    void thisAndNewOfARecordNestedInAClassResolveToTheRecord() throws Exception {
        CallGraph graph = build(fixture());

        // FR3.1：クラスの中に入れ子になった record の new と this(...) は、その record のコンストラクタに解決される（外側のクラスのコンストラクタではない）
        assertThat(edges(graph))
                .contains(
                        "Factory#inner() -> Outer$Inner#<init>(java.lang.String,int)",
                        "Factory#shortInner() -> Outer$Inner#<init>(java.lang.String)",
                        "Outer$Inner#<init>(java.lang.String) -> Outer$Inner#<init>(java.lang.String,int)",
                        "Outer$Inner#<init>(java.lang.String,int) -> Validate#notBlankInner(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.endsWith(" -> Outer#<init>(java.lang.String,int)"));
    }

    @Test
    void constructorsWithTheSameNumberOfParametersAreNotConfused() throws Exception {
        CallGraph graph = build(fixture());

        // レビューの指摘 R-01：compact constructor と、引数の数が同じで型の違うコンストラクタを持つ record。それぞれの new は、型の合うコンストラクタ
        // だけに辺を持つ（引数の数だけで compact constructor に結び付けない）
        String compact = "Pair#<init>(java.lang.String,int)";
        String swapped = "Pair#<init>(int,java.lang.String)";
        String widened = "Pair#<init>(java.lang.String,long)";
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#pair() -> "))
                .containsExactly("Factory#pair() -> " + compact);
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#swappedPair() -> "))
                .containsExactly("Factory#swappedPair() -> " + swapped);
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#longPair() -> "))
                .containsExactly("Factory#longPair() -> " + widened);
        // 書かれたコンストラクタの this(...) は compact constructor へ、compact constructor の中の呼び出しにも辺がある
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Pair#"))
                .containsExactlyInAnyOrder(
                        swapped + " -> " + compact,
                        widened + " -> " + compact,
                        compact + " -> Mark#pair(java.lang.String)");
    }

    @Test
    void thisAndNewOfARecordNestedInARecordResolveToTheNestedRecord() throws Exception {
        CallGraph graph = build(fixture());

        // レビューの指摘 R-02：record の中に入れ子になった record の new と this(...) は、その record のコンストラクタに解決される（外側の record のではない）
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#core() -> ")
                        || e.startsWith("Factory#shortCore() -> ")
                        || e.startsWith("Shell$Core#"))
                .containsExactlyInAnyOrder(
                        "Factory#core() -> Shell$Core#<init>(java.lang.String,int)",
                        "Factory#shortCore() -> Shell$Core#<init>(java.lang.String)",
                        "Shell$Core#<init>(java.lang.String) -> Shell$Core#<init>(java.lang.String,int)",
                        "Shell$Core#<init>(java.lang.String,int) -> Mark#core(java.lang.String)");
        // 外側の record は、外側の record の new と this(...) だけから呼ばれる
        assertThat(edges(graph))
                .filteredOn(e -> e.contains(" -> Shell#"))
                .containsExactlyInAnyOrder(
                        "Factory#shell() -> Shell#<init>(java.lang.String,int)",
                        "Factory#shortShell() -> Shell#<init>(java.lang.String)",
                        "Shell#<init>(java.lang.String) -> Shell#<init>(java.lang.String,int)");
        assertThat(edges(graph)).contains("Shell#<init>(java.lang.String,int) -> Mark#shell(java.lang.String)");
    }

    @Test
    void thisAndNewOfARecordNestedInAnEnumResolveToTheRecord() throws Exception {
        CallGraph graph = build(fixture());

        // レビューの指摘 R-02：enum の中に入れ子になった record の new と this(...) は、その record のコンストラクタに解決される（enum のではない）
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Factory#entry() -> ")
                        || e.startsWith("Factory#shortEntry() -> ")
                        || e.startsWith("Kind$Entry#"))
                .containsExactlyInAnyOrder(
                        "Factory#entry() -> Kind$Entry#<init>(java.lang.String,int)",
                        "Factory#shortEntry() -> Kind$Entry#<init>(java.lang.String)",
                        "Kind$Entry#<init>(java.lang.String) -> Kind$Entry#<init>(java.lang.String,int)",
                        "Kind$Entry#<init>(java.lang.String,int) -> Mark#entry(java.lang.String)");
        // enum のコンストラクタは、enum の定数 A("a", 1) の初期化（<clinit>）からだけ呼ばれる
        assertThat(edges(graph))
                .filteredOn(e -> e.contains(" -> Kind#"))
                .containsExactly("Kind#<clinit>() -> Kind#<init>(java.lang.String,int)");
    }

    @Test
    void thisAndNewOfALocalRecordDoNotResolveToTheEnclosingClass() throws Exception {
        StructureResult structure = fixture();
        CallGraph graph = build(structure);

        // レビューの指摘 R-02：メソッドの中で宣言するローカルの record は、構造の解析ではメソッドを持たず、その行と中の呼び出しは囲むメソッドのものになる
        // （BR3.1）。その new と this(...) はローカルの record のコンストラクタに解決されて辺を作らず（囲むクラスのコンストラクタの辺にならない）、
        // 外部の呼び出しにも未解決にも数えない
        assertThat(structure.methods())
                .extracting(m -> m.signature().text().replace(P, ""))
                .filteredOn(s -> s.startsWith("Locals"))
                .containsExactlyInAnyOrder(
                        "Locals#<init>(java.lang.String,int)", "Locals#describe()", "Locals#points()");
        assertThat(edges(graph))
                .filteredOn(e -> e.startsWith("Locals#") || e.contains(" -> Locals#"))
                .containsExactlyInAnyOrder(
                        "Factory#make() -> Locals#points()", "Locals#points() -> Mark#point(java.lang.String)");
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void externalCallsAreCountedExactly() throws Exception {
        CallGraph graph = build(fixture());

        // FR4.3：外部の呼び出しの数を等号で確かめる（ソースのコンストラクタの呼び出しが黙って外部に数えられたら分かる）。
        // Objects.requireNonNull（Money）1、isBlank・isEmpty（Validate）3、new
        // IllegalArgumentException（Validate）4、List.of（Factory）1
        assertThat(graph.externalCallCount()).isEqualTo(9);
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal() throws Exception {
        StructureResult structure = new Sources(temp.resolve("unmapped"))
                .add("q/Target.java", """
                        package q;
                        public class Target {
                            public Target(int value) {}
                        }
                        """)
                .add("p/Use.java", """
                        package p;
                        import q.Target;
                        public class Use {
                            void run() {
                                new Target(1);
                            }
                        }
                        """)
                .analyze();
        SymbolSolverCallGraphBuilder builder = new SymbolSolverCallGraphBuilder(
                List.of(), new JarInspector(), UnmappedConstructorTypeSolver::new, ResolutionCache::new);

        CallGraph graph = builder.build(structure, ClasspathSpec.empty());

        // FR4.8・FR2.1：ソースの型のコンストラクタに解決されたのに、ソースのシグネチャに結び付けられないときは、外部の呼び出しに数えず NOT_IN_SOURCE の未解決にする
        assertThat(graph.externalCallCount()).isZero();
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.caller().text() + " " + u.expressionText())
                .containsExactly(Reason.NOT_IN_SOURCE + " p.Use#run() new Target(1)");
        assertThat(graph.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.CALL_UNRESOLVED)
                .extracting(Diagnostic::message)
                .containsExactly("NOT_IN_SOURCE(unmapped source constructor q.Target): new Target(1)");
        assertThat(graph.callSites()).isEmpty();
    }
}
