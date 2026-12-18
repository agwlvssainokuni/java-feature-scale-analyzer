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
import cherry.fsa.core.MethodSelector;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 本体のないソースのメソッド（インターフェース・抽象クラス・enum の抽象メソッド）の宣言への辺を確かめる、再発を防ぐテスト（implicit-close-abstract FR2.1〜FR2.5、FR3.3・FR3.4）。
 *
 * <p>直す前は、呼び出し先を本体のある実装にだけ広げ、静的に決まった宣言そのものを呼び出し先に入れなかった。実装がラムダで作られうるときは、辺も未解決も記録しなかった。
 */
class AbstractDeclarationEdgesTest {

    /** 起点のメソッド {@code p.Use#run()}。 */
    private static final String ENTRY = "p.Use#run()";

    @TempDir
    Path temp;

    /** 解析の結果：グラフと、起点 {@code p.Use#run()} から到達したメソッド。 */
    private record Result(CallGraph graph, List<String> reached) {

        /** 呼び出し元が {@code p.Use} の辺を {@code 行 呼び出し先 呼び出し先の数} の形で。 */
        List<String> edges() {
            return graph.callSites().stream()
                    .filter(c -> c.caller().declaringType().equals("p.Use"))
                    .map(c -> c.line() + " " + c.callee().text() + " " + c.dispatchTargetCount())
                    .toList();
        }
    }

    private Result analyze(String... files) throws IOException {
        Sources sources = new Sources(temp);
        for (int i = 0; i < files.length; i += 2) {
            sources.add(files[i], files[i + 1]);
        }
        MethodSelector entry = MethodSelector.parse(ENTRY);
        StructureResult structure = sources.analyze(Set.of(entry));
        CallGraph graph = CallGraphBuilder.create(List.of()).build(structure, ClasspathSpec.empty());
        List<String> reached = ReachabilityAnalyzer.create()
                .analyze(graph, structure, List.of(new FeatureDefinition("F", null, List.of(entry))))
                .reaches()
                .stream()
                .map(r -> r.signature().text())
                .toList();
        return new Result(graph, reached);
    }

    @Test
    void interfaceCallReachesTheDeclarationAndEveryImplementation() throws IOException {
        Result result = analyze(
                "p/PaymentService.java",
                "package p;\npublic interface PaymentService {\n    void pay();\n}\n",
                "p/Card.java",
                "package p;\npublic class Card implements PaymentService {\n    public void pay() {}\n}\n",
                "p/Bank.java",
                "package p;\npublic class Bank implements PaymentService {\n    public void pay() {}\n}\n",
                "p/Use.java",
                """
                package p;
                public class Use {
                    private PaymentService payment;
                    public void run() {
                        payment.pay();
                    }
                }
                """);

        // dispatchTargetCount は宣言を含めた数（同じ呼び出し箇所の行の数と同じ）
        assertThat(result.edges())
                .containsExactly("5 p.Bank#pay() 3", "5 p.Card#pay() 3", "5 p.PaymentService#pay() 3");
        assertThat(result.reached()).contains("p.PaymentService#pay()", "p.Bank#pay()", "p.Card#pay()");
        assertThat(result.graph().unresolved()).isEmpty();
    }

    @Test
    void interfaceWithoutImplementationGetsAnEdgeAndStaysNoImplementation() throws IOException {
        Result result = analyze(
                "p/Gateway.java",
                "package p;\npublic interface Gateway {\n    void send();\n    void stop();\n}\n",
                "p/Use.java",
                """
                package p;
                public class Use {
                    private Gateway gateway;
                    public void run() {
                        gateway.send();
                    }
                }
                """);

        assertThat(result.edges()).containsExactly("5 p.Gateway#send() 1");
        assertThat(result.reached()).contains("p.Gateway#send()").doesNotContain("p.Gateway#stop()");
        // 同じ呼び出し箇所が、辺と NO_IMPLEMENTATION の未解決の両方に出る
        assertThat(result.graph().unresolved())
                .extracting(u -> u.callSiteId() + " " + u.reason())
                .containsExactly("p/Use.java:5:17 " + Reason.NO_IMPLEMENTATION);
        assertThat(result.graph().callSites())
                .filteredOn(c -> c.callee().name().equals("send"))
                .extracting(CallSite::callSiteId)
                .containsExactly("p/Use.java:5:17");
    }

    @Test
    void interfaceImplementedOnlyByLambdasGetsAnEdgeAndIsNotUnresolved() throws IOException {
        Result result =
                analyze("p/Hook.java", "package p;\npublic interface Hook {\n    void fire();\n}\n", "p/Use.java", """
                package p;
                public class Use {
                    private final Hook hook = () -> {};
                    public void run() {
                        hook.fire();
                    }
                }
                """);

        assertThat(result.edges()).contains("5 p.Hook#fire() 1");
        assertThat(result.reached()).contains("p.Hook#fire()");
        assertThat(result.graph().unresolved()).isEmpty();
    }

    @Test
    void interfaceImplementedOnlyByALocalEnumGetsAnEdgeAndIsNotUnresolved() throws IOException {
        // ローカルの enum の実装は、ローカルのクラス・record と同じく、作った場所の囲むメソッドとしてたどられる（9.6.3）。
        // 抽象メソッドの宣言への辺だけを作り、NO_IMPLEMENTATION にしない
        Result result = analyze(
                "p/Shape.java", "package p;\npublic interface Shape {\n    int area();\n}\n", "p/Use.java", """
                package p;
                public class Use {
                    public void run() {
                        enum Square implements Shape {
                            ONE;
                            public int area() { return 1; }
                        }
                        measure(Square.ONE);
                    }
                    void measure(Shape shape) {
                        shape.area();
                    }
                }
                """);

        assertThat(result.edges()).containsExactly("8 p.Use#measure(p.Shape) 1", "11 p.Shape#area() 1");
        assertThat(result.reached()).contains("p.Shape#area()");
        assertThat(result.graph().unresolved()).isEmpty();
    }

    @Test
    void callsToMembersOfALocalEnumMakeNoEdgeAndAreNotUnresolved() throws IOException {
        // ローカルの enum のメソッド・コンストラクタ・暗黙のメンバー（values・valueOf・name）への呼び出しは、辺も未解決も作らない（9.6.3）。
        // その中の呼び出しは、囲むメソッドの呼び出しとしてたどる
        Result result = analyze("p/Use.java", """
                package p;
                public class Use {
                    public void run() {
                        enum Level {
                            LOW(1) {
                                int weight() { return helper(); }
                            },
                            HIGH(2);
                            private final int code;
                            Level(int code) { this.code = code; }
                            int weight() { return code; }
                        }
                        Level.LOW.weight();
                        Level.valueOf("HIGH").name();
                        Level.values();
                    }
                    static int helper() { return 0; }
                }
                """);

        assertThat(result.edges()).containsExactly("6 p.Use#helper() 1");
        assertThat(result.reached()).containsExactlyInAnyOrder("p.Use#run()", "p.Use#helper()");
        assertThat(result.graph().unresolved()).isEmpty();
    }

    @Test
    void abstractClassMethodsAndMethodReferencesReachTheDeclaration() throws IOException {
        Result result = analyze(
                "p/Shape.java",
                "package p;\npublic abstract class Shape {\n    abstract int area();\n}\n",
                "p/Square.java",
                "package p;\npublic class Square extends Shape {\n    int area() { return 1; }\n}\n",
                "p/Use.java",
                """
                package p;
                import java.util.function.IntSupplier;
                public class Use {
                    private Shape shape;
                    public void run() {
                        shape.area();
                        IntSupplier size = shape::area;
                        size.getAsInt();
                    }
                }
                """);

        assertThat(result.edges())
                .containsExactly(
                        "6 p.Shape#area() 2", "6 p.Square#area() 2", "7 p.Shape#area() 2", "7 p.Square#area() 2");
        assertThat(result.reached()).contains("p.Shape#area()", "p.Square#area()");
    }

    @Test
    void inheritedAbstractMethodReachesTheParentDeclaration() throws IOException {
        Result result = analyze(
                "p/Named.java",
                "package p;\npublic interface Named {\n    String name();\n}\n",
                "p/Person.java",
                "package p;\npublic interface Person extends Named {\n    int age();\n}\n",
                "p/Bob.java",
                """
                package p;
                public class Bob implements Person {
                    public String name() { return "bob"; }
                    public int age() { return 1; }
                }
                """,
                "p/Use.java",
                """
                package p;
                public class Use {
                    private Person person;
                    public void run() {
                        person.name();
                    }
                }
                """);

        // 足す宣言は静的に解決された親の宣言（Named#name()）
        assertThat(result.edges()).containsExactly("5 p.Bob#name() 2", "5 p.Named#name() 2");
        assertThat(result.reached()).contains("p.Named#name()");
    }

    @Test
    void abstractMethodOfAnEnumReachesTheDeclaration() throws IOException {
        Result result = analyze("p/Op.java", """
                package p;
                public enum Op {
                    ADD {
                        int apply() { return 1; }
                    };
                    abstract int apply();
                }
                """, "p/Use.java", """
                package p;
                public class Use {
                    private Op op;
                    public void run() {
                        op.apply();
                    }
                }
                """);

        assertThat(result.edges()).contains("5 p.Op#apply() 2", "5 p.Op$ADD#apply() 2");
        assertThat(result.reached()).contains("p.Op#apply()", "p.Op$ADD#apply()");
    }

    @Test
    void objectMethodRedeclaredInAnInterfaceReachesTheDeclaration() throws IOException {
        Result result = analyze(
                "p/Key.java",
                "package p;\npublic interface Key {\n    boolean equals(Object other);\n    String text();\n}\n",
                "p/Use.java",
                """
                package p;
                public class Use {
                    private Key key;
                    public void run() {
                        key.equals(null);
                    }
                }
                """);

        assertThat(result.edges()).contains("5 p.Key#equals(java.lang.Object) 1");
        assertThat(result.reached()).contains("p.Key#equals(java.lang.Object)");
    }

    @Test
    void defaultMethodsAndExternalDeclarationsAreUnchanged() throws IOException {
        Result result = analyze(
                "p/Greeter.java",
                "package p;\npublic interface Greeter {\n    default String greet() { return \"hi\"; }\n}\n",
                "p/Loud.java",
                "package p;\npublic class Loud implements Greeter {}\n",
                "p/Job.java",
                "package p;\npublic class Job implements Runnable {\n    public void run() {}\n}\n",
                "p/Plain.java",
                "package p;\npublic class Plain {\n    public void go() {}\n}\n",
                "p/Use.java",
                """
                package p;
                public class Use {
                    private Greeter greeter;
                    private Runnable job;
                    private Plain plain;
                    public void run() {
                        greeter.greet();
                        job.run();
                        plain.go();
                    }
                }
                """);

        // default メソッドは本体があるのでそのまま。Runnable#run() の宣言はソースにない。本体のあるメソッドはそのまま
        assertThat(result.edges()).containsExactly("7 p.Greeter#greet() 1", "8 p.Job#run() 1", "9 p.Plain#go() 1");
        assertThat(result.graph().unresolved()).isEmpty();
    }
}
