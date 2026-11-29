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
 * 入れ子の enum のコンストラクタの {@code this(...)} の辺を確かめる、再発を防ぐテスト（enum-ctor-cleanup FR2.1〜FR2.4）。
 *
 * <p>直す前は、JavaParser の型の解決の部品が {@code this(...)} の呼び出し先を、いちばん近くで囲むクラス（{@code ClassOrInterfaceDeclaration}）の
 * コンストラクタから探すため、クラスの中（クラスの中の record の中を含む）に入れ子になった enum の {@code this(...)} が、外側のクラスの引数の合う
 * コンストラクタ（合成の既定のコンストラクタを含む）への辺になっていた。
 */
class EnumConstructorEdgesTest {

    private static final String P = "com.example.enumctor.";

    @TempDir
    Path temp;

    /** フィクスチャ {@code fixtures/callgraph/enum-constructors} のソースを読み、構造の解析をする。 */
    private StructureResult fixture() throws IOException, URISyntaxException {
        Path fixture = Path.of(EnumConstructorEdgesTest.class
                .getResource("/fixtures/callgraph/enum-constructors/src/main/java")
                .toURI());
        Sources sources = new Sources(temp.resolve("enum-constructors"));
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

    /** 呼び出し元か呼び出し先が、指定した型のメソッドである辺。 */
    private static List<String> edgesOf(CallGraph graph, String type) {
        return edges(graph).stream()
                .filter(e -> e.startsWith(type + "#") || e.contains(" -> " + type + "#"))
                .toList();
    }

    @Test
    void thisOfAnEnumNestedInAClassWithAMatchingConstructorResolvesToTheEnum() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.1：外側のクラスに同じ引数の形のコンストラクタ Outer(String,int) があっても、enum の this(name, 0) はその enum のコンストラクタへの辺
        assertThat(edgesOf(graph, "Outer$Color"))
                .containsExactlyInAnyOrder(
                        "Outer$Color#<clinit>() -> Outer$Color#<init>(java.lang.String)",
                        "Outer$Color#<clinit>() -> Outer$Color#<init>(java.lang.String,int)",
                        "Outer$Color#<init>(java.lang.String) -> Outer$Color#<init>(java.lang.String,int)",
                        "Outer$Color#<init>(java.lang.String,int) -> Mark#color(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.contains(" -> Outer#"));
    }

    @Test
    void thisOfAnEnumNestedInAClassWithOnlyTheDefaultConstructorResolvesToTheEnum() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.1・FR2.4：外側のクラスが合成の既定のコンストラクタだけを持つとき、enum の this() はその enum の引数のないコンストラクタへの辺
        assertThat(edgesOf(graph, "DefaultOuter$Size"))
                .containsExactlyInAnyOrder(
                        "DefaultOuter$Size#<clinit>() -> DefaultOuter$Size#<init>(java.lang.String)",
                        "DefaultOuter$Size#<init>(java.lang.String) -> DefaultOuter$Size#<init>()",
                        "DefaultOuter$Size#<init>(java.lang.String) -> Mark#size(java.lang.String)",
                        "DefaultOuter$Size#<init>() -> Mark#size(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.contains(" -> DefaultOuter#"));
    }

    @Test
    void thisOfAnEnumNestedInARecordInAClassResolvesToTheEnum() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.1：クラスの中の record の中の enum の this(name, 0) は、外側のクラスの Holder(String,int) ではなく、その enum のコンストラクタへの辺
        assertThat(edgesOf(graph, "Holder$Slot$Level"))
                .containsExactlyInAnyOrder(
                        "Holder$Slot$Level#<clinit>() -> Holder$Slot$Level#<init>(java.lang.String)",
                        "Holder$Slot$Level#<init>(java.lang.String) -> Holder$Slot$Level#<init>(java.lang.String,int)",
                        "Holder$Slot$Level#<init>(java.lang.String,int) -> Mark#level(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.contains(" -> Holder#"));
    }

    @Test
    void enumConstantsWithBodiesCreateTheEnumAndItsThisResolvesToTheEnum() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.4：本体を持つ定数 SQUARE("s") { ... } の作成は enum のコンストラクタへの辺のまま。その this(name, 0) は外側のクラスの
        // Shapes(String,int) ではなく、その enum のコンストラクタへの辺
        assertThat(edgesOf(graph, "Shapes$Shape"))
                .containsExactlyInAnyOrder(
                        "Shapes$Shape#<clinit>() -> Shapes$Shape#<init>(java.lang.String)",
                        "Shapes$Shape#<clinit>() -> Shapes$Shape#<init>(java.lang.String,int)",
                        "Shapes$Shape#<init>(java.lang.String) -> Shapes$Shape#<init>(java.lang.String,int)",
                        "Shapes$Shape#<init>(java.lang.String,int) -> Mark#shape(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.contains(" -> Shapes#"));
    }

    @Test
    void thisWithoutArgumentsOfAnEnumNestedInAClassResolvesToTheEnum() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.4：外側のクラスに明示した引数のないコンストラクタ Plain() があっても、enum の this() はその enum の引数のないコンストラクタへの辺
        assertThat(edgesOf(graph, "Plain$Mode"))
                .containsExactlyInAnyOrder(
                        "Plain$Mode#<clinit>() -> Plain$Mode#<init>(java.lang.String)",
                        "Plain$Mode#<init>(java.lang.String) -> Plain$Mode#<init>()",
                        "Plain$Mode#<init>(java.lang.String) -> Mark#mode(java.lang.String)",
                        "Plain$Mode#<init>() -> Mark#mode(java.lang.String)");
        assertThat(edges(graph)).noneMatch(e -> e.contains(" -> Plain#"));
    }

    @Test
    void topLevelEnumsKeepTheirEdges() throws Exception {
        CallGraph graph = build(fixture());

        // FR2.2・FR2.4：最上位の enum の定数の作成、this(name, 0)、引数のない形からの this("default") は、これまでどおりその enum のコンストラクタへの辺
        assertThat(edgesOf(graph, "Top"))
                .containsExactlyInAnyOrder(
                        "Top#<clinit>() -> Top#<init>(java.lang.String)",
                        "Top#<clinit>() -> Top#<init>(java.lang.String,int)",
                        "Top#<clinit>() -> Top#<init>()",
                        "Top#<init>(java.lang.String) -> Top#<init>(java.lang.String,int)",
                        "Top#<init>() -> Top#<init>(java.lang.String)",
                        "Top#<init>(java.lang.String,int) -> Mark#top(java.lang.String)");
    }

    @Test
    void noCallIsUnresolvedOrCountedAsExternal() throws Exception {
        CallGraph graph = build(fixture());

        // FR1.3・FR2.2：自前の解決に任せても未解決は増えず、ソースのコンストラクタの呼び出しが外部の呼び出しに数えられない（等号で確かめる）
        assertThat(graph.unresolved()).isEmpty();
        assertThat(graph.externalCallCount()).isZero();
    }
}
