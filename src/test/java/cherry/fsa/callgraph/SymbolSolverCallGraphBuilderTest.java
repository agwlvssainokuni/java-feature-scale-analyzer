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
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.testing.TestJars;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 型の解決の部品による呼び出し先の決定（Step 6、BR1・BR4〜BR6・BR9、FR3.1・FR3.5・FR3.6・FR3.11）。 */
class SymbolSolverCallGraphBuilderTest {

    @TempDir
    Path temp;

    private CallGraph build(Sources sources) {
        return build(sources.analyze(), ClasspathSpec.empty());
    }

    private static CallGraph build(StructureResult structure, ClasspathSpec classpath) {
        return CallGraphBuilder.create(List.of()).build(structure, classpath);
    }

    /** {@code 呼び出し元の名前->呼び出し先} の並び。 */
    private static List<String> edges(CallGraph graph) {
        return graph.callSites().stream()
                .map(c -> c.caller().name() + "->" + c.callee().text())
                .toList();
    }

    private static final String SERVICE = """
            package a;
            public class Service {
                public void validate(String id) {}
                public String normalize(String id) { return id; }
                public Service self() { return this; }
                public void go() {}
            }
            """;

    @Test
    void callOnFieldReceiverIsResolvedWithItsPosition() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Service.java", SERVICE).add("a/Controller.java", """
                package a;
                public class Controller {
                    private final Service service = new Service();
                    public void place(String id) {
                        service.validate(id);
                    }
                }
                """));

        assertThat(edges(graph))
                .containsExactly("<init>->a.Service#<init>()", "place->a.Service#validate(java.lang.String)");
        CallSite site = graph.callSites().get(1);
        assertThat(site.dispatchTargetCount()).isEqualTo(1);
        assertThat(site.callSiteId()).isEqualTo("a/Controller.java:5:17");
        assertThat(graph.syntheticMethods())
                .extracting(MethodSignature::text)
                .containsExactly("a.Controller#<init>()", "a.Service#<init>()");
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void callsAcrossModulesAndCyclesAreResolved() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("web/src/main/java/com/example/web/OrderController.java", """
                        package com.example.web;
                        import com.example.core.OrderService;
                        public class OrderController {
                            private final OrderService service;
                            public OrderController(OrderService service) { this.service = service; }
                            public void order() { service.place(); }
                        }
                        """)
                .add("core/src/main/java/com/example/core/OrderService.java", """
                        package com.example.core;
                        public class OrderService {
                            public void place() { ping(3); }
                            void ping(int n) { if (n > 0) pong(n - 1); }
                            void pong(int n) { if (n > 0) ping(n - 1); }
                        }
                        """));

        assertThat(edges(graph))
                .containsExactly(
                        "place->com.example.core.OrderService#ping(int)",
                        "ping->com.example.core.OrderService#pong(int)",
                        "pong->com.example.core.OrderService#ping(int)",
                        "order->com.example.core.OrderService#place()");
    }

    @Test
    void chainedCallsOnReturnValuesAreResolved() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Service.java", SERVICE).add("a/Chain.java", """
                package a;
                public class Chain {
                    private Service service;
                    public void run(String id) {
                        service.self().self().validate(service.normalize(id));
                    }
                }
                """));

        assertThat(edges(graph))
                .containsExactly(
                        "run->a.Service#self()",
                        "run->a.Service#self()",
                        "run->a.Service#validate(java.lang.String)",
                        "run->a.Service#normalize(java.lang.String)");
        assertThat(graph.callSites()).extracting(CallSite::callSiteId).doesNotHaveDuplicates();
    }

    @Test
    void jdkCallsAreCountedAsExternalAndNotUnresolved() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Util.java", """
                package a;
                import java.util.List;
                import java.util.Objects;
                public class Util {
                    private List<String> items;
                    public void add(Object input) {
                        Objects.requireNonNull(input);
                        items.add("x");
                        "s".length();
                    }
                }
                """));

        assertThat(graph.callSites()).isEmpty();
        assertThat(graph.unresolved()).isEmpty();
        assertThat(graph.externalCallCount()).isEqualTo(3);
    }

    @Test
    void reflectionExternalLibrariesAndUnknownReceiversAreUnresolved() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Dyn.java", """
                package a;
                import org.external.Client;
                import org.external.Factory;
                public class Dyn {
                    private Client client;
                    public void run() throws Exception {
                        Class<?> type = Class.forName("a.Dyn");
                        type.getMethod("run").invoke(this);
                        client.send();
                        Factory.create().start();
                    }
                }
                """));

        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly(
                        "DYNAMIC Class.forName(\"a.Dyn\")",
                        "DYNAMIC type.getMethod(\"run\").invoke(this)",
                        "NOT_IN_SOURCE client.send()",
                        "NOT_IN_SOURCE Factory.create()",
                        "RECEIVER_UNKNOWN Factory.create().start()");
        assertThat(graph.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.CALL_UNRESOLVED)
                .hasSize(5);
    }

    /** コードのレビューの R-04：受け手の型が分かるのに部品が JDK の連鎖でつまずいたときは RECEIVER_UNKNOWN にしない（BR6.1）。 */
    @Test
    void failuresWithAKnownReceiverAreNotReceiverUnknown() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/Shape.java", "package p;\npublic interface Shape {\n    double area();\n}\n")
                .add("p/Use.java", """
                        package p;
                        import java.util.List;
                        import java.util.stream.Collectors;
                        import org.lib.Lib;
                        public class Use {
                            void run(List<Shape> shapes, StringBuilder text) {
                                List<Double> areas = shapes.stream().map(Shape::area).collect(Collectors.toList());
                                text.append(Lib.name());
                                Lib.create().start();
                            }
                        }
                        """));

        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly(
                        // symbol-resolver-fix（FR3.1）：以前は stream().map(Shape::area).collect(...) の式を RESOLVER_ERROR と
                        // 期待していた。これは構文木に SymbolResolver がなく、メソッド参照を引数にする呼び出しの型の推論が
                        // 「Symbol resolution not configured」で失敗するという不具合の症状だった。直した後は JDK の呼び出し
                        // （外部の呼び出し）として数えられ、未解決にならない
                        // 受け手（StringBuilder）は分かるが、引数の型がどこにもない
                        "NOT_IN_SOURCE text.append(Lib.name())",
                        "NOT_IN_SOURCE Lib.name()",
                        "NOT_IN_SOURCE Lib.create()",
                        // 受け手は見つからない型の呼び出しの戻り値で、本当に分からない
                        "RECEIVER_UNKNOWN Lib.create().start()");
    }

    @Test
    void lambdasAndMethodReferencesResolveToTheirTargets() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Service.java", SERVICE).add("a/Batch.java", """
                package a;
                import java.util.List;
                public class Batch {
                    private Service service;
                    public void run(List<String> ids) {
                        ids.forEach(id -> service.validate(id));
                        ids.forEach(this::process);
                    }
                    void process(String id) {}
                }
                """));

        assertThat(edges(graph))
                .containsExactly("run->a.Service#validate(java.lang.String)", "run->a.Batch#process(java.lang.String)");
        assertThat(graph.externalCallCount()).isEqualTo(2);
    }

    /** コードのレビューの R-01：{@code Type::new} は {@code Type#<init>(...)} への呼び出し（BR3.2）。 */
    @Test
    void constructorReferencesCallTheMatchingConstructor() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/A.java", "package p;\npublic class A {\n    public A() { init(); }\n    void init() {}\n}\n")
                .add("p/B.java", "package p;\npublic class B {}\n")
                .add("p/Pt.java", "package p;\npublic record Pt(int x) {}\n")
                .add("p/C.java", "package p;\npublic class C {\n    public C(int a) {}\n    public C(String s) {}\n}\n")
                .add("p/Use.java", """
                        package p;
                        import java.util.ArrayList;
                        import java.util.List;
                        import java.util.function.Function;
                        import java.util.function.Supplier;
                        import java.util.stream.Stream;
                        import org.external.Missing;
                        public class Use {
                            void run() {
                                Supplier<A> a = A::new;
                                Supplier<B> b = B::new;
                                Function<Integer, Pt> pt = Pt::new;
                                Supplier<List<String>> list = ArrayList::new;
                                Function<String, C> c = C::new;
                                Stream.of(1, 2).map(C::new).toList();
                                Function<Integer, String[]> array = String[]::new;
                                Supplier<Missing> missing = Missing::new;
                            }
                        }
                        """));

        assertThat(graph.callSites())
                .filteredOn(c -> c.relativePath().equals("p/Use.java"))
                .extracting(c -> c.line() + " " + c.callee().text() + " " + c.dispatchTargetCount())
                .containsExactly(
                        "10 p.A#<init>() 1",
                        // 書かれていない既定のコンストラクタと record の正準コンストラクタ（BR3.4）
                        "11 p.B#<init>() 1",
                        "12 p.Pt#<init>(int) 1",
                        "14 p.C#<init>(java.lang.String) 1",
                        // 引数の数が同じコンストラクタが2つ：Integer はボクシングで C(int) に合う
                        "15 p.C#<init>(int) 1");
        // ArrayList::new は JDK のコンストラクタ（外部の呼び出し）。Stream.of・map・toList の 3 件も外部
        assertThat(graph.externalCallCount()).isEqualTo(4);
        // 配列の作成は呼び出しではない。ソースにも JDK にもない型は NOT_IN_SOURCE
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly("NOT_IN_SOURCE Missing::new");
        // コンストラクタの中の呼び出しにも辺がある（A::new から到達できる）
        assertThat(edges(graph)).contains("<init>->p.A#init()");
    }

    @Test
    void constructorReferenceWithoutAFunctionalTypeNeedsASingleConstructor() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/One.java", "package p;\npublic class One {\n    public One(int a) {}\n}\n")
                .add("p/C.java", "package p;\npublic class C {\n    public C(int a) {}\n    public C(String s) {}\n}\n")
                .add("p/Use.java", """
                        package p;
                        import org.external.Sink;
                        public class Use {
                            void run(Sink sink) {
                                sink.accept(One::new);
                                sink.accept(C::new);
                            }
                        }
                        """));

        assertThat(graph.callSites()).extracting(c -> c.callee().text()).containsExactly("p.One#<init>(int)");
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly(
                        "NOT_IN_SOURCE sink.accept(One::new)", "NOT_IN_SOURCE sink.accept(C::new)", "AMBIGUOUS C::new");
    }

    @Test
    void overloadsAreResolvedByArgumentTypes() throws IOException {
        CallGraph graph = build(new Sources(temp).add("a/Over.java", """
                package a;
                public class Over {
                    void put(String s) {}
                    void put(int i) {}
                    public void call(Object unknown) {
                        put("text");
                        put(1);
                        put(unknown.hashCode() > 0 ? 1 : 2);
                    }
                }
                """));

        assertThat(edges(graph))
                .containsExactly(
                        "call->a.Over#put(java.lang.String)", "call->a.Over#put(int)", "call->a.Over#put(int)");
        assertThat(graph.unresolved()).isEmpty();
    }

    /** コードのレビューの R-03：自前の解決は、名前と引数の数だけで呼び出し先を決めない（BR6.1・Q4）。 */
    @Test
    void fallbackNeedsKnownMatchingArgumentTypes() throws IOException {
        CallGraph graph = build(
                new Sources(temp).add("p/S.java", """
                        package p;
                        import java.util.ArrayList;
                        public class S extends ArrayList<String> {
                            public boolean add(int x) { return true; }
                        }
                        """).add("p/Box.java", """
                        package p;
                        public class Box {
                            public void put(Object value) {}
                            public void take(String text) {}
                        }
                        """).add("p/Use.java", """
                        package p;
                        import org.lib.Lib;
                        public class Use {
                            void run(S s, Box box, Lib lib) {
                                s.add(Lib.name());
                                box.put(lib.value());
                                box.take(null);
                            }
                        }
                        """));

        // S#add(int) への辺は作らない（本当の呼び出し先は親の add(String) でありうる）
        assertThat(edges(graph)).containsExactly("run->p.Box#take(java.lang.String)");
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly(
                        "NOT_IN_SOURCE s.add(Lib.name())",
                        "NOT_IN_SOURCE Lib.name()",
                        "NOT_IN_SOURCE box.put(lib.value())",
                        "NOT_IN_SOURCE lib.value()");
    }

    @Test
    void fallbackAdoptsOnlyCandidatesWhoseArgumentTypesMatch() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/Shape.java", "package p;\npublic interface Shape {}\n")
                .add("p/Square.java", "package p;\npublic class Square implements Shape {}\n")
                .add("p/Canvas.java", """
                        package p;
                        import org.missing.Thing;
                        public class Canvas {
                            public void draw(Shape shape) {}
                            public void draw(Thing thing) {}
                            public void label(String text) {}
                            public void label(Thing thing) {}
                            public void keep(Object value) {}
                            public void keep(Thing thing) {}
                            public void count(long n) {}
                            public void count(Thing thing) {}
                        }
                        """)
                .add("p/Use.java", """
                        package p;
                        public class Use {
                            void run(Canvas canvas, Square square) {
                                canvas.draw(square);
                                canvas.label("a");
                                canvas.keep(2);
                                canvas.count(3);
                            }
                        }
                        """));

        // 候補の引数の型（Thing）が見つからないので型の解決の部品は決められず、自前の解決で、引数の型が合うものだけを採る
        assertThat(edges(graph))
                .containsExactly(
                        // Square は Shape を実装する（ソースの型の階層）
                        "run->p.Canvas#draw(p.Shape)",
                        "run->p.Canvas#label(java.lang.String)",
                        // int はボクシングで Object に渡せる
                        "run->p.Canvas#keep(java.lang.Object)");
        // int を long へ広げる変換は扱わない（推測せず未解決にする）
        assertThat(graph.unresolved())
                .extracting(u -> u.reason() + " " + u.expressionText())
                .containsExactly("AMBIGUOUS canvas.count(3)");
    }

    @Test
    void interfaceCallsExpandToImplementationsOrNoImplementation() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/PaymentService.java", "package p;\npublic interface PaymentService { void pay(); }\n")
                .add(
                        "p/Card.java",
                        "package p;\npublic class Card implements PaymentService { public void pay() {} }\n")
                .add(
                        "p/Bank.java",
                        "package p;\npublic class Bank implements PaymentService { public void pay() {} }\n")
                .add("p/Gateway.java", "package p;\npublic interface Gateway { void send(); void close(); }\n")
                .add("p/Checkout.java", """
                        package p;
                        public class Checkout {
                            private PaymentService payment;
                            private Gateway gateway;
                            public void run() {
                                payment.pay();
                                gateway.send();
                            }
                        }
                        """));

        // implicit-close-abstract FR2：抽象メソッドの宣言も呼び出し先に入り、dispatchTargetCount は宣言を含めた数。
        // 実装のない Gateway#send() は、宣言への辺と NO_IMPLEMENTATION の未解決の両方に出る
        assertThat(graph.callSites())
                .extracting(c -> c.callee().text() + " " + c.dispatchTargetCount())
                .containsExactly("p.Bank#pay() 3", "p.Card#pay() 3", "p.PaymentService#pay() 3", "p.Gateway#send() 1");
        assertThat(graph.unresolved()).extracting(UnresolvedCall::reason).containsExactly(Reason.NO_IMPLEMENTATION);
    }

    /** コードのレビューの R-02：JDK のインターフェース・親のクラスのメソッドへの呼び出しも、ソースの実装へ広げる（FR3.4・BR4.1）。 */
    @Test
    void callsToJdkMethodsExpandToSourceImplementations() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/Job.java", "package p;\npublic class Job implements Runnable {\n    public void run() {}\n}\n")
                .add("p/Base.java", "package p;\npublic abstract class Base implements Runnable {}\n")
                .add("p/Impl.java", """
                        package p;
                        public class Impl extends Base {
                            public void run() { help(); }
                            void help() {}
                        }
                        """)
                .add("p/Op.java", """
                        package p;
                        import java.util.function.IntBinaryOperator;
                        public enum Op implements IntBinaryOperator {
                            ADD { public int applyAsInt(int a, int b) { return a + b; } };
                        }
                        """)
                .add("p/Names.java", """
                        package p;
                        import java.util.ArrayList;
                        public class Names extends ArrayList<String> {
                            @Override public boolean add(String s) { return super.add(s.trim()); }
                            public boolean add(int x) { return false; }
                        }
                        """)
                .add("p/Use.java", """
                        package p;
                        import java.util.List;
                        public class Use {
                            void run(Base b, Op op, Names names, List<String> list) {
                                Runnable r = new Job();
                                r.run();
                                b.run();
                                Op.ADD.applyAsInt(1, 2);
                                names.add("x");
                                list.add("y");
                                "s".length();
                            }
                        }
                        """));

        assertThat(graph.callSites())
                .filteredOn(c -> c.caller().name().equals("run")
                        && c.caller().declaringType().equals("p.Use"))
                .extracting(c -> c.line() + " " + c.callee().text() + " " + c.dispatchTargetCount())
                .containsExactly(
                        "5 p.Job#<init>() 1",
                        // Runnable の実装：受け手の型（JDK）を実装するソースの型すべて
                        "6 p.Impl#run() 2",
                        "6 p.Job#run() 2",
                        // 抽象クラスは JDK のインターフェースからだけメソッドを受け継ぐ
                        "7 p.Impl#run() 1",
                        // enum の定数の本体が JDK のインターフェースのメソッドを実装する
                        "8 p.Op$ADD#applyAsInt(int,int) 1",
                        // ソースのメソッドに解決したもの（これまでどおり）
                        "9 p.Names#add(java.lang.String) 1",
                        // List<String> の受け手：ArrayList を継承した Names も実装の1つ。List#add(E) を上書きするのは
                        // add(String) だけ（add(int) は上書きでない）
                        "10 p.Names#add(java.lang.String) 1");
        // Impl#run の先も辿れる
        assertThat(edges(graph)).contains("run->p.Impl#help()");
        assertThat(graph.unresolved()).isEmpty();
        // super.add・trim・length はソースに実装がない（外部の呼び出し）
        assertThat(graph.externalCallCount()).isEqualTo(3);
    }

    /** BR1.2：受け手の宣言の型が java.lang.Object（範囲のない型変数を含む）なら、ソースの上書きへ広げず外部の呼び出しに数える。 */
    @Test
    void objectReceiversAreExternalCallsNotExpandedToOverrides() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/Foo.java", """
                        package p;
                        public class Foo {
                            @Override public boolean equals(Object other) { return false; }
                            @Override public String toString() { return "foo"; }
                        }
                        """)
                .add("p/Job.java", "package p;\npublic class Job implements Runnable {\n    public void run() {}\n}\n")
                .add("p/Use.java", """
                        package p;
                        public class Use {
                            void run(Object x) {
                                Object o = new Foo();
                                o.equals(x);
                                Runnable r = new Job();
                                r.run();
                            }
                            <T> void f(T t) {
                                t.toString();
                            }
                            <R extends Runnable> void g(R job) {
                                job.run();
                            }
                        }
                        """));

        assertThat(graph.callSites())
                .filteredOn(c -> c.relativePath().equals("p/Use.java"))
                .extracting(c ->
                        c.caller().name() + " " + c.line() + " " + c.callee().text())
                .containsExactly(
                        "run 4 p.Foo#<init>()",
                        "run 6 p.Job#<init>()",
                        // Runnable の受け手はこれまでどおりソースの実装へ広げる
                        "run 7 p.Job#run()",
                        // 範囲のある型変数は、その範囲の型（Runnable）の受け手
                        "g 13 p.Job#run()");
        // o.equals(x) と t.toString() は外部の呼び出し（Foo#equals・Foo#toString への辺はない）
        assertThat(graph.externalCallCount()).isEqualTo(2);
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void contributedCallSitesAreAddedOrIgnored() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("p/A.java", "package p;\npublic class A {\n    public void a() {}\n    public void b() {}\n}\n")
                .analyze();
        MethodSignature a = new MethodSignature("p.A", "a", List.of());
        MethodSignature b = new MethodSignature("p.A", "b", List.of());
        MethodSignature outside = new MethodSignature("java.lang.String", "length", List.of());
        CallEdgeContributor contributor = (s, g) -> List.of(
                new CallSite(CallSite.idOf("p/A.java", 3, 5), a, b, "p/A.java", 3, 5, 1),
                new CallSite(CallSite.idOf("p/A.java", 3, 5), a, b, "p/A.java", 3, 5, 1),
                new CallSite(CallSite.idOf("p/A.java", 3, 5), a, outside, "p/A.java", 3, 5, 1));

        CallGraph graph = CallGraphBuilder.create(List.of(contributor)).build(structure, ClasspathSpec.empty());

        assertThat(edges(graph)).containsExactly("a->p.A#b()");
        assertThat(graph.diagnostics())
                .filteredOn(d -> d.kind() == DiagnosticKind.CONTRIBUTION_IGNORED)
                .extracting(d -> d.message().substring(d.message().indexOf("ignored: ") + 9))
                .containsExactly("call site already exists", "callee is not a source method");
    }

    @Test
    void dependencyJarsResolveOverloadsAndReduceUnresolvedCalls() throws IOException {
        Path jar = TestJars.compileToJar(
                temp.resolve("w"),
                temp.resolve("lib.jar"),
                Map.of(
                        "org/lib/Money.java", "package org.lib;\npublic class Money {}\n",
                        "org/lib/Bank.java",
                                "package org.lib;\npublic class Bank { public Money withdraw() { return new Money(); } }\n"));
        StructureResult structure =
                new Sources(temp.resolve("p")).add("a/Ledger.java", """
                        package a;
                        import org.lib.Bank;
                        import org.lib.Money;
                        public class Ledger {
                            private Bank bank;
                            void record(Money money) {}
                            void record(String text) {}
                            public void close() {
                                record(bank.withdraw());
                            }
                        }
                        """).analyze();

        CallGraph without = build(structure, ClasspathSpec.empty());
        CallGraph with = build(structure, new ClasspathSpec(List.of(jar)));

        assertThat(edges(without)).isEmpty();
        assertThat(without.unresolved())
                .extracting(UnresolvedCall::reason)
                // 列の順：record(...) が先、引数の bank.withdraw() が後。
                // record(...) は、引数の型（Bank の戻り値）が依存 JAR がないと見つからないので NOT_IN_SOURCE（BR6.1。
                // コードのレビューの R-03 の直しの前は、候補が複数あることから AMBIGUOUS にしていた）
                .containsExactly(Reason.NOT_IN_SOURCE, Reason.NOT_IN_SOURCE);
        assertThat(edges(with)).containsExactly("close->a.Ledger#record(org.lib.Money)");
        assertThat(with.unresolved()).isEmpty();
        assertThat(with.externalCallCount()).isEqualTo(1);
    }

    @Test
    void controlCharactersAndLongExpressionsAreQuoted() throws IOException {
        String longArgument = "x".repeat(300);
        CallGraph graph = build(new Sources(temp).add("a/Odd.java", """
                package a;
                import org.external.Client;
                public class Odd {
                    private Client client;
                    public void run() {
                        client.send("\u001b[31m");
                        client.send("%s");
                    }
                }
                """.formatted(longArgument)));

        assertThat(graph.unresolved()).hasSize(2);
        assertThat(graph.unresolved().get(0).expressionText())
                .doesNotContain("\u001b")
                .contains("\\u001B");
        assertThat(graph.unresolved().get(1).expressionText()).hasSize(201).endsWith("…");
    }

    @Test
    void typeNamesAndOverrideListsAreResolvedOnlyOnce() throws IOException {
        StringBuilder calls = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            calls.append("        payment.pay(); java.util.List.of(\"a\").size(); new Other().go();\n");
        }
        StructureResult structure = new Sources(temp)
                .add("p/PaymentService.java", "package p;\npublic interface PaymentService { void pay(); }\n")
                .add(
                        "p/Card.java",
                        "package p;\npublic class Card implements PaymentService { public void pay() {} }\n")
                .add("p/Other.java", "package p;\npublic class Other { public void go() {} }\n")
                .add(
                        "p/Many.java",
                        "package p;\npublic class Many {\n    private PaymentService payment;\n    void run() {\n"
                                + calls + "    }\n}\n")
                .analyze();
        CountingTypeSolver.Counts counts = new CountingTypeSolver.Counts();
        ResolutionCache cache = new ResolutionCache();
        SymbolSolverCallGraphBuilder builder = new SymbolSolverCallGraphBuilder(
                List.of(), new JarInspector(), inner -> new CountingTypeSolver(inner, counts), () -> cache);

        CallGraph graph = builder.build(structure, ClasspathSpec.empty());

        // 1 行に pay() の 2 件（Card#pay() と、宣言の PaymentService#pay()。implicit-close-abstract FR2.1）・合成の Other#<init>()・go()
        // の 4 件
        assertThat(graph.callSites()).hasSize(200);
        assertThat(graph.externalCallCount()).isEqualTo(100);
        assertThat(counts.maxPerSolverAndName()).isEqualTo(1);
        // 上書きの一覧は、宣言ごとに1回（PaymentService#pay() と Other#go() の 2 つ。呼び出しは 100 回）
        assertThat(cache.targetComputations()).isEqualTo(2);
    }

    @Test
    void recordCanonicalConstructorIsSynthetic() throws IOException {
        CallGraph graph = build(new Sources(temp)
                .add("p/Line.java", "package p;\npublic record Line(String id, int quantity) {}\n")
                .add(
                        "p/Use.java",
                        "package p;\npublic class Use {\n    Line make() { return new Line(\"a\", 1); }\n}\n"));

        assertThat(edges(graph)).containsExactly("make->p.Line#<init>(java.lang.String,int)");
        assertThat(graph.syntheticMethods())
                .extracting(MethodSignature::text)
                .contains("p.Line#<init>(java.lang.String,int)");
    }

    @Test
    void sameFqcnInTwoModulesUsesTheCallersModuleOrIsAmbiguous() throws IOException {
        String same = "package dup;\npublic class Same {\n    public Same() {}\n    public void hello() {}\n}\n";
        CallGraph graph = build(new Sources(temp)
                .add("m1/src/main/java/dup/Same.java", same)
                .add("m2/src/main/java/dup/Same.java", same)
                .add(
                        "m2/src/main/java/app/Two.java",
                        "package app;\nclass Two {\n    void run(dup.Same s) { s.hello(); }\n}\n")
                .add(
                        "m3/src/main/java/app/Three.java",
                        "package app;\nclass Three {\n    void run(dup.Same s) { s.hello(); }\n}\n"));

        assertThat(graph.callSites())
                .extracting(c -> c.relativePath() + " " + c.callee().text())
                .containsExactly("m2/src/main/java/app/Two.java dup.Same@m2/src/main/java/dup/Same.java:2#hello()");
        assertThat(graph.unresolved())
                .extracting(u -> u.relativePath() + " " + u.reason())
                .containsExactly("m3/src/main/java/app/Three.java AMBIGUOUS");
    }

    @Test
    void sameInputGivesTheSameGraph() throws IOException {
        Sources sources = new Sources(temp).add("a/Service.java", SERVICE).add("a/Controller.java", """
                package a;
                public class Controller {
                    private final Service service = new Service();
                    public void place(String id) { service.validate(service.normalize(id)); service.go(); }
                }
                """);
        StructureResult structure = sources.analyze();

        assertThat(build(structure, ClasspathSpec.empty())).isEqualTo(build(structure, ClasspathSpec.empty()));
    }
}
