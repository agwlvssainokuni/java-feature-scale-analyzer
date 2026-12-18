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

import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 型の階層と上書きの判定（Step 4、BR4.1〜BR4.3）。 */
class TypeHierarchyTest {

    @TempDir
    Path temp;

    private final ResolutionCache cache = new ResolutionCache();

    private TypeHierarchy hierarchy(Sources sources) {
        StructureResult structure = sources.analyze();
        return structure.parsed().onParserThread(() -> TypeHierarchy.of(structure, cache));
    }

    private static MethodSignature sig(String type, String name, String... parameters) {
        return new MethodSignature(type, name, List.of(parameters));
    }

    private static List<String> texts(List<MethodSignature> signatures) {
        return signatures.stream().map(MethodSignature::text).toList();
    }

    @Test
    void interfaceCallReachesAllImplementations() throws IOException {
        TypeHierarchy h = hierarchy(
                new Sources(temp)
                        .add(
                                "p/PaymentService.java",
                                "package p;\npublic interface PaymentService { void pay(int amount); }\n")
                        .add(
                                "p/CardPayment.java",
                                "package p;\npublic class CardPayment implements PaymentService { public void pay(int amount) {} }\n")
                        .add(
                                "p/BankPayment.java",
                                "package p;\npublic class BankPayment implements PaymentService { public void pay(int amount) {} }\n"));

        List<MethodSignature> targets = h.dispatchTargets("p.PaymentService", sig("p.PaymentService", "pay", "int"));

        assertThat(texts(targets)).containsExactly("p.BankPayment#pay(int)", "p.CardPayment#pay(int)");
        assertThat(h.subtypes("p.PaymentService")).containsExactly("p.BankPayment", "p.CardPayment");
    }

    @Test
    void concreteClassCallIncludesItselfAndOverrides() throws IOException {
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add(
                        "p/OrderService.java",
                        "package p;\npublic class OrderService { public void place() {} public void other() {} }\n")
                .add(
                        "p/SpecialOrderService.java",
                        "package p;\npublic class SpecialOrderService extends OrderService { @Override public void place() {} }\n")
                .add("p/Plain.java", "package p;\npublic class Plain extends OrderService {}\n"));

        assertThat(texts(h.dispatchTargets("p.OrderService", sig("p.OrderService", "place"))))
                .containsExactly("p.OrderService#place()", "p.SpecialOrderService#place()");
        // 子の型の宣言の型で呼べば、その下だけ
        assertThat(texts(h.dispatchTargets("p.SpecialOrderService", sig("p.OrderService", "place"))))
                .containsExactly("p.SpecialOrderService#place()");
        assertThat(texts(h.dispatchTargets("p.Plain", sig("p.OrderService", "place"))))
                .containsExactly("p.OrderService#place()");
    }

    @Test
    void genericInterfaceIsImplementedWithTheTypeArgument() throws IOException {
        TypeHierarchy h = hierarchy(
                new Sources(temp)
                        .add("p/Order.java", "package p;\npublic class Order {}\n")
                        .add("p/Invoice.java", "package p;\npublic class Invoice {}\n")
                        .add("p/Handler.java", "package p;\npublic interface Handler<T> { void handle(T value); }\n")
                        .add("p/OrderHandler.java", """
                        package p;
                        public class OrderHandler implements Handler<Order> {
                            public void handle(Order value) {}
                            public void handle(Invoice value) {}
                        }
                        """)
                        .add("p/Base.java", "package p;\npublic abstract class Base<X> implements Handler<X> {}\n")
                        .add(
                                "p/InvoiceHandler.java",
                                "package p;\npublic class InvoiceHandler extends Base<Invoice> { public void handle(Invoice value) {} }\n")
                        .add(
                                "p/RawHandler.java",
                                "package p;\n@SuppressWarnings(\"rawtypes\")\npublic class RawHandler implements Handler { public void handle(Object value) {} }\n"));

        List<MethodSignature> targets = h.dispatchTargets("p.Handler", sig("p.Handler", "handle", "java.lang.Object"));

        assertThat(texts(targets))
                .containsExactly(
                        "p.InvoiceHandler#handle(p.Invoice)",
                        "p.OrderHandler#handle(p.Order)",
                        "p.RawHandler#handle(java.lang.Object)");
    }

    @Test
    void inheritedImplementationSatisfiesTheInterface() throws IOException {
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add("p/Greeter.java", "package p;\npublic interface Greeter { void greet(); }\n")
                .add("p/Base.java", "package p;\npublic class Base { public void greet() {} }\n")
                .add("p/Impl.java", "package p;\npublic class Impl extends Base implements Greeter {}\n"));

        assertThat(texts(h.dispatchTargets("p.Greeter", sig("p.Greeter", "greet"))))
                .containsExactly("p.Base#greet()");
    }

    @Test
    void defaultMethodsCountAsImplementations() throws IOException {
        TypeHierarchy h = hierarchy(
                new Sources(temp)
                        .add(
                                "p/Named.java",
                                "package p;\npublic interface Named { default String name() { return \"\"; } }\n")
                        .add("p/Keeps.java", "package p;\npublic class Keeps implements Named {}\n")
                        .add(
                                "p/Changes.java",
                                "package p;\npublic class Changes implements Named { public String name() { return \"x\"; } }\n"));

        assertThat(texts(h.dispatchTargets("p.Named", sig("p.Named", "name"))))
                .containsExactly("p.Changes#name()", "p.Named#name()");
        assertThat(texts(h.dispatchTargets("p.Keeps", sig("p.Named", "name")))).containsExactly("p.Named#name()");
    }

    @Test
    void nonVirtualMethodsAreNotExpanded() throws IOException {
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add("p/Parent.java", """
                        package p;
                        public class Parent {
                            public static void s() {}
                            private void p() {}
                            public final void f() {}
                            public void v() {}
                            public Parent() {}
                        }
                        """)
                .add("p/Leaf.java", "package p;\npublic final class Leaf { public void m() {} }\n")
                .add("p/R.java", "package p;\npublic record R(int a) { public int twice() { return a * 2; } }\n"));

        assertThat(h.isNonVirtual(sig("p.Parent", "s"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.Parent", "p"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.Parent", "f"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.Parent", "<init>"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.Leaf", "m"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.R", "twice"))).isTrue();
        assertThat(h.isNonVirtual(sig("p.Parent", "v"))).isFalse();
    }

    @Test
    void noImplementationGivesNoTargetsAndAnonymousOnlyIsRecognised() throws IOException {
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add("p/Gateway.java", "package p;\npublic interface Gateway { void send(); void close(); }\n")
                .add("p/Listener.java", "package p;\npublic interface Listener { void on(); void off(); }\n")
                .add("p/Callback.java", "package p;\npublic interface Callback { void call(); }\n")
                .add("p/User.java", """
                        package p;
                        public class User {
                            void run() {
                                Listener l = new Listener() { public void on() {} public void off() {} };
                                Callback c = () -> {};
                            }
                        }
                        """));

        assertThat(h.dispatchTargets("p.Gateway", sig("p.Gateway", "send"))).isEmpty();
        assertThat(h.mayBeImplementedAnonymously("p.Gateway")).isFalse();
        assertThat(h.dispatchTargets("p.Listener", sig("p.Listener", "on"))).isEmpty();
        assertThat(h.mayBeImplementedAnonymously("p.Listener")).isTrue();
        assertThat(h.mayBeImplementedAnonymously("p.Callback")).isTrue();
    }

    @Test
    void localClassesRecordsAndEnumsCountAsAnonymousImplementations() throws IOException {
        // ローカルのクラス・record・enum は型として記録しないので、それが継承・実装した型（と、その親の型）は、実装が見えない型として印を付ける
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add("p/Base.java", "package p;\npublic interface Base { void base(); }\n")
                .add("p/ByClass.java", "package p;\npublic interface ByClass { void a(); }\n")
                .add("p/ByRecord.java", "package p;\npublic interface ByRecord { void b(); }\n")
                .add("p/ByEnum.java", "package p;\npublic interface ByEnum extends Base { void c(); }\n")
                .add("p/Unused.java", "package p;\npublic interface Unused { void d(); }\n")
                .add("p/User.java", """
                        package p;
                        public class User {
                            void run() {
                                class C implements ByClass { public void a() {} }
                                record R() implements ByRecord { public void b() {} }
                                enum E implements ByEnum {
                                    ONE;
                                    public void c() {}
                                    public void base() {}
                                }
                            }
                        }
                        """));

        assertThat(h.mayBeImplementedAnonymously("p.ByClass")).isTrue();
        assertThat(h.mayBeImplementedAnonymously("p.ByRecord")).isTrue();
        assertThat(h.mayBeImplementedAnonymously("p.ByEnum")).isTrue();
        assertThat(h.mayBeImplementedAnonymously("p.Base")).isTrue();
        assertThat(h.mayBeImplementedAnonymously("p.Unused")).isFalse();
        assertThat(h.dispatchTargets("p.ByEnum", sig("p.ByEnum", "c"))).isEmpty();
    }

    @Test
    void resultsAreComputedOnlyOnce() throws IOException {
        TypeHierarchy h = hierarchy(new Sources(temp)
                .add("p/A.java", "package p;\npublic interface A { void m(); }\n")
                .add("p/B.java", "package p;\npublic class B implements A { public void m() {} }\n"));

        for (int i = 0; i < 3; i++) {
            h.dispatchTargets("p.A", sig("p.A", "m"));
            h.subtypes("p.A");
        }

        assertThat(cache.targetComputations()).isEqualTo(1);
        assertThat(cache.subtypeComputations()).isEqualTo(1);
    }
}
