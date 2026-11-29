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
 * record のコンストラクタへの辺を確かめる、再発を防ぐテスト（record-ctor-edges FR1・FR2・FR3.1・FR4.1〜FR4.3・FR4.6〜FR4.8）。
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
        return CallGraphBuilder.create().build(structure, ClasspathSpec.empty());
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
