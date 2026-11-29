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

import cherry.fsa.callgraph.CallSiteCollector.Found;
import cherry.fsa.callgraph.CallSiteCollector.Kind;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 呼び出しの式の収集と呼び出し元（Step 5、BR2・BR3、FR3.2・FR3.3、NFR9.8）。 */
class CallSiteCollectorTest {

    @TempDir
    Path temp;

    private record Collected(List<Found> found, List<MethodSignature> synthetic) {}

    private Collected collect(Sources sources) {
        StructureResult structure = sources.analyze();
        return structure.parsed().onParserThread(() -> {
            TypeHierarchy hierarchy = TypeHierarchy.of(structure, new ResolutionCache());
            SyntheticMethods synthetic = SyntheticMethods.of(structure, hierarchy);
            return new Collected(CallSiteCollector.collect(structure, hierarchy, synthetic), synthetic.all());
        });
    }

    /** {@code 種類 行 呼び出し元の名前（,区切り） 式の先頭} の形にする。 */
    private static List<String> describe(List<Found> found) {
        return found.stream()
                .map(f -> f.kind() + " " + f.line() + " "
                        + f.callers().stream()
                                .map(c -> c.declaringType()
                                                .substring(c.declaringType().lastIndexOf('.') + 1) + "#" + c.name()
                                        + c.parameterTypes().size())
                                .collect(Collectors.joining(","))
                        + (f.callee() == null ? "" : " -> " + f.callee().text()))
                .toList();
    }

    @Test
    void eachCallExpressionIsRecordedWithItsPosition() throws IOException {
        Collected c = collect(new Sources(temp).add("p/X.java", """
                package p;
                class X {
                    void a() {
                        y();
                        this.y();
                    }
                    void y() {}
                }
                """));

        assertThat(describe(c.found())).containsExactly("METHOD_CALL 4 X#a0", "METHOD_CALL 5 X#a0");
        assertThat(c.found().get(1).callSiteId()).isEqualTo("p/X.java:5:14");
    }

    @Test
    void lambdasMethodReferencesAndAnonymousClassesBelongToTheEnclosingMethod() throws IOException {
        Collected c = collect(new Sources(temp).add("p/X.java", """
                package p;
                import java.util.List;
                class X {
                    void run(List<String> list) {
                        list.forEach(x -> handle(x));
                        list.forEach(this::handle);
                        Runnable r = new Runnable() {
                            public void run() { handle("a"); }
                        };
                    }
                    void handle(String s) {}
                }
                """));

        assertThat(describe(c.found()))
                .containsExactly(
                        "METHOD_CALL 5 X#run1",
                        "METHOD_CALL 5 X#run1",
                        "METHOD_CALL 6 X#run1",
                        "METHOD_REFERENCE 6 X#run1",
                        "OBJECT_CREATION 7 X#run1",
                        "METHOD_CALL 8 X#run1");
    }

    @Test
    void instanceInitializationBelongsToEachConstructorExceptDelegatingOnes() throws IOException {
        Collected c = collect(new Sources(temp).add("p/X.java", """
                        package p;
                        class X {
                            int a = f();
                            { g(); }
                            X() {}
                            X(int v) { this(); }
                            X(String s) {}
                            int f() { return 1; }
                            void g() {}
                        }
                        """).add("p/Y.java", """
                        package p;
                        class Y {
                            int b = h();
                            int h() { return 2; }
                        }
                        """));

        assertThat(describe(c.found()))
                .containsExactly(
                        "METHOD_CALL 3 X#<init>0,X#<init>1",
                        "METHOD_CALL 4 X#<init>0,X#<init>1",
                        "EXPLICIT_CONSTRUCTOR 6 X#<init>1",
                        "METHOD_CALL 3 Y#<init>0");
        assertThat(c.found().getFirst().callers())
                .extracting(MethodSignature::text)
                .containsExactly("p.X#<init>()", "p.X#<init>(java.lang.String)");
        assertThat(c.synthetic()).extracting(MethodSignature::text).containsExactly("p.Y#<init>()");
    }

    @Test
    void staticInitializationBelongsToClinit() throws IOException {
        Collected c = collect(new Sources(temp).add("p/X.java", """
                package p;
                class X {
                    static int s = h();
                    static { k(); }
                    X() {}
                    static int h() { return 1; }
                    static void k() {}
                }
                """));

        assertThat(describe(c.found())).containsExactly("METHOD_CALL 3 X#<clinit>0", "METHOD_CALL 4 X#<clinit>0");
        assertThat(c.synthetic()).extracting(MethodSignature::text).containsExactly("p.X#<clinit>()");
    }

    @Test
    void implicitSuperIsRecordedOnlyWhenTheParentIsInTheSource() throws IOException {
        Collected c = collect(new Sources(temp)
                .add("p/Parent.java", "package p;\nclass Parent {\n    Parent() {}\n}\n")
                .add("p/Child.java", "package p;\nclass Child extends Parent {\n    Child() {}\n}\n")
                .add("p/Kid.java", "package p;\nclass Kid extends Parent {}\n")
                .add("p/Grand.java", "package p;\nclass Grand extends Kid {\n    Grand(int a) { super(); }\n}\n")
                .add("p/Plain.java", "package p;\nclass Plain {\n    Plain() {}\n}\n")
                .add("p/Ext.java", "package p;\nclass Ext extends java.util.ArrayList<String> {\n    Ext() {}\n}\n"));

        assertThat(describe(c.found()))
                .containsExactly(
                        "IMPLICIT_SUPER 3 Child#<init>0 -> p.Parent#<init>()",
                        "EXPLICIT_CONSTRUCTOR 3 Grand#<init>1",
                        "IMPLICIT_SUPER 2 Kid#<init>0 -> p.Parent#<init>()");
    }

    @Test
    void enumConstantsAreConstructorCallsFromClinit() throws IOException {
        Collected c = collect(new Sources(temp).add("p/Color.java", """
                package p;
                enum Color {
                    RED(1), GREEN(f()) {
                        int code() { return g(); }
                    };
                    Color(int v) {}
                    int code() { return 0; }
                    static int f() { return 2; }
                    static int g() { return 3; }
                }
                """));

        assertThat(describe(c.found()))
                .containsExactly(
                        "ENUM_CONSTANT 3 Color#<clinit>0",
                        "ENUM_CONSTANT 3 Color#<clinit>0",
                        "METHOD_CALL 3 Color#<clinit>0",
                        "METHOD_CALL 4 Color$GREEN#code0");
    }

    @Test
    void veryLongConcatenationDoesNotOverflowTheStack() throws IOException {
        StringBuilder source = new StringBuilder("package p;\nclass Long {\n    String s() {\n        return \"\"");
        for (int i = 0; i < 30_000; i++) {
            source.append(" + f()");
        }
        source.append(";\n    }\n    String f() { return \"\"; }\n}\n");

        Collected c = collect(new Sources(temp).add("p/Long.java", source.toString()));

        assertThat(c.found()).hasSize(30_000).allMatch(f -> f.kind() == Kind.METHOD_CALL);
    }
}
