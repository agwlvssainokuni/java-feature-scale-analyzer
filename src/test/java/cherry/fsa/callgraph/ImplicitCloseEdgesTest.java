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
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * try-with-resources が暗黙に呼ぶ {@code close()} への辺を確かめる、再発を防ぐテスト（implicit-close-abstract FR1.1〜FR1.4、FR3.1・FR3.2）。
 *
 * <p>直す前は、呼び出しの式を集める部品が try-with-resources の資源を呼び出しの式として扱わず、資源の型の {@code close()} への辺も、未解決も記録しなかった。
 */
class ImplicitCloseEdgesTest {

    @TempDir
    Path temp;

    /** ソースの {@code AutoCloseable}。{@code close()} の中から {@code Util#after()} を呼ぶ。 */
    private static final String RES = """
            package p;
            public class Res implements AutoCloseable {
                @Override
                public void close() { Util.after(); }
            }
            """;

    private static final String UTIL = """
            package p;
            public class Util {
                static void after() {}
                static void work() {}
            }
            """;

    private CallGraph build(String use, String... more) throws IOException {
        Sources sources = new Sources(temp).add("p/Res.java", RES).add("p/Util.java", UTIL);
        for (int i = 0; i < more.length; i += 2) {
            sources.add(more[i], more[i + 1]);
        }
        sources.add("p/Use.java", use);
        return CallGraphBuilder.create(List.of()).build(sources.analyze(), ClasspathSpec.empty());
    }

    /** {@code close} への辺を {@code 呼び出し箇所 呼び出し元の名前->呼び出し先 呼び出し先の数} の形で。 */
    private static List<String> closeEdges(CallGraph graph) {
        return graph.callSites().stream()
                .filter(c -> c.callee().name().equals("close"))
                .map(c -> c.callSiteId() + " " + c.caller().name() + "->"
                        + c.callee().text() + " " + c.dispatchTargetCount())
                .toList();
    }

    @Test
    void declaredResourceCallsTheCloseOfItsType() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    void go() throws Exception {
                        try (Res r = new Res()) {
                            Util.work();
                        }
                    }
                }
                """);

        // 位置は資源の宣言の始まり（型の位置）。new Res() の位置（4:22）とは重ならない
        assertThat(closeEdges(graph)).containsExactly("p/Use.java:4:14 go->p.Res#close() 1");
        // close() の中から呼ぶメソッドへも辺がある
        assertThat(graph.callSites())
                .extracting(c -> c.caller().text() + "->" + c.callee().text())
                .contains("p.Res#close()->p.Util#after()", "p.Use#go()->p.Res#<init>()");
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void varResourceUsesTheTypeOfItsInitializer() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    void go() throws Exception {
                        try (var r = new Res()) {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph)).containsExactly("p/Use.java:4:14 go->p.Res#close() 1");
    }

    @Test
    void existingVariableAndFieldResourcesUseTheTypeOfTheExpression() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    private final Res f = new Res();
                    void go() throws Exception {
                        Res r = new Res();
                        try (r) {
                            Util.work();
                        }
                        try (this.f) {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph))
                .containsExactly("p/Use.java:6:14 go->p.Res#close() 1", "p/Use.java:9:14 go->p.Res#close() 1");
    }

    @Test
    void eachResourceIsACallSiteWithCatchAndFinally() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    void go() {
                        try (Res a = new Res(); Res b = new Res()) {
                            Util.work();
                        } catch (Exception e) {
                            Util.work();
                        } finally {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph))
                .containsExactly("p/Use.java:4:14 go->p.Res#close() 1", "p/Use.java:4:33 go->p.Res#close() 1");
    }

    @Test
    void resourceInALambdaBelongsToTheEnclosingMethod() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    void go() {
                        Runnable task = () -> {
                            try (Res r = new Res()) {
                                Util.work();
                            } catch (Exception e) {
                                throw new IllegalStateException(e);
                            }
                        };
                        task.run();
                    }
                }
                """);

        assertThat(closeEdges(graph)).containsExactly("p/Use.java:5:18 go->p.Res#close() 1");
    }

    @Test
    void closeOverriddenBySourceSubtypesExpandsToTheOverrides() throws IOException {
        CallGraph graph = build(
                """
                package p;
                import java.io.InputStream;
                public class Use {
                    void go() throws Exception {
                        try (Base b = new Sub()) {
                            Util.work();
                        }
                        try (InputStream in = new MyStream()) {
                            Util.work();
                        }
                        try (Sealed s = new Sealed()) {
                            Util.work();
                        }
                    }
                }
                """,
                "p/Base.java",
                "package p;\npublic class Base implements AutoCloseable {\n    public void close() {}\n}\n",
                "p/Sub.java",
                "package p;\npublic class Sub extends Base {\n    @Override public void close() {}\n}\n",
                "p/MyStream.java",
                """
                package p;
                import java.io.InputStream;
                public class MyStream extends InputStream {
                    @Override public int read() { return -1; }
                    @Override public void close() {}
                }
                """,
                "p/Sealed.java",
                "package p;\npublic final class Sealed implements AutoCloseable {\n    public void close() {}\n}\n");

        assertThat(closeEdges(graph))
                .containsExactly(
                        // ソースの型の close() は、子の型の上書きへ広げる
                        "p/Use.java:5:14 go->p.Base#close() 2",
                        "p/Use.java:5:14 go->p.Sub#close() 2",
                        // JDK の型（InputStream）の close() は、ソースの子の型の上書きへの辺
                        "p/Use.java:8:14 go->p.MyStream#close() 1",
                        // final のクラスは広げない
                        "p/Use.java:11:14 go->p.Sealed#close() 1");
    }

    @Test
    void typeVariableResourcesUseTheirBound() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    <T extends Res> void go(T t) throws Exception {
                        try (t) {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph)).containsExactly("p/Use.java:4:14 go->p.Res#close() 1");
    }

    @Test
    void abstractCloseOfASourceInterfaceReachesTheDeclarationAndTheImplementation() throws IOException {
        CallGraph graph = build(
                """
                package p;
                public class Use {
                    void go() throws Exception {
                        try (Conn c = new SqlConn()) {
                            Util.work();
                        }
                    }
                }
                """,
                "p/Conn.java",
                "package p;\npublic interface Conn extends AutoCloseable {\n    @Override\n    void close();\n}\n",
                "p/SqlConn.java",
                "package p;\npublic class SqlConn implements Conn {\n    public void close() {}\n}\n");

        // FR1.4：close() がソースのインターフェースの抽象メソッドなら、宣言（FR2）と実装の両方への辺
        assertThat(closeEdges(graph))
                .containsExactly("p/Use.java:4:14 go->p.Conn#close() 2", "p/Use.java:4:14 go->p.SqlConn#close() 2");
    }

    @Test
    void positionOfFinalAndAnnotatedResourcesIncludesTheModifiers() throws IOException {
        CallGraph graph = build("""
                package p;
                public class Use {
                    void go() throws Exception {
                        try (final Res a = new Res(); @SuppressWarnings("all") Res b = new Res()) {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph))
                .containsExactly("p/Use.java:4:14 go->p.Res#close() 1", "p/Use.java:4:39 go->p.Res#close() 1");
    }

    @Test
    void jdkResourcesAreExternalCalls() throws IOException {
        CallGraph without = build("""
                package p;
                import java.io.StringReader;
                public class Use {
                    void go() {
                        StringReader r = new StringReader("x");
                    }
                }
                """);
        CallGraph with = build("""
                package p;
                import java.io.StringReader;
                public class Use {
                    void go() {
                        try (StringReader r = new StringReader("x")) {
                        }
                    }
                }
                """);

        // StringReader#close() は外部の呼び出しとして1つ増える（辺にも未解決にもならない）
        assertThat(closeEdges(with)).isEmpty();
        assertThat(with.unresolved()).isEmpty();
        assertThat(with.externalCallCount()).isEqualTo(without.externalCallCount() + 1);
    }

    @Test
    void resourcesOfUnknownTypesAreUnresolved() throws IOException {
        CallGraph graph = build("""
                package p;
                import org.missing.Thing;
                public class Use {
                    void go(Thing source) throws Exception {
                        try (Thing t = source) {
                            Util.work();
                        }
                    }
                }
                """);

        assertThat(closeEdges(graph)).isEmpty();
        assertThat(graph.unresolved())
                .extracting(u -> u.callSiteId() + " " + u.reason() + " " + u.expressionText())
                .containsExactly("p/Use.java:5:14 NOT_IN_SOURCE Thing t = source");
        assertThat(graph.unresolved().getFirst().reason()).isEqualTo(Reason.NOT_IN_SOURCE);
    }
}
