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
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SourceOnlyCallGraphBuilderTest {

    private final CallGraphBuilder builder = new SourceOnlyCallGraphBuilder();

    @TempDir
    Path temp;

    private final List<SourceFile> files = new ArrayList<>();
    private final Map<String, FileLineProfile> profiles = new HashMap<>();

    private void source(String relativePath, String content) throws IOException {
        Path file = temp.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
        SourceFile sourceFile = new SourceFile(relativePath, ".", false, file);
        files.add(sourceFile);
        profiles.put(relativePath, LineClassifier.create().classify(sourceFile, Files.readAllBytes(file)));
    }

    private CallGraph build() {
        StructureResult structure = StructureAnalyzer.create().analyze(files, profiles, Set.of());
        return builder.build(structure, ClasspathSpec.empty());
    }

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
                public void go() {}
            }
            """;

    @Test
    void callOnFieldReceiverIsResolved() throws IOException {
        source("a/Service.java", SERVICE);
        source("a/Controller.java", """
                package a;
                public class Controller {
                    private final Service service = new Service();
                    public void place(String id) {
                        service.validate(id);
                    }
                }
                """);

        CallGraph graph = build();

        assertThat(edges(graph)).containsExactly("place->a.Service#validate(java.lang.String)");
        CallSite site = graph.callSites().getFirst();
        assertThat(site.dispatchTargetCount()).isEqualTo(1);
        assertThat(site.callSiteId()).isEqualTo("a/Controller.java:5:17");
        assertThat(site.line()).isEqualTo(5);
        assertThat(site.column()).isEqualTo(17);
    }

    @Test
    void thisAndUnqualifiedCallsResolveToOwnType() throws IOException {
        source("a/Worker.java", """
                package a;
                public class Worker {
                    public void run() {
                        this.step();
                        step();
                        Worker.helper();
                    }
                    void step() {}
                    static void helper() {}
                }
                """);

        CallGraph graph = build();

        assertThat(edges(graph))
                .containsExactly("run->a.Worker#step()", "run->a.Worker#step()", "run->a.Worker#helper()");
        assertThat(graph.unresolved()).isEmpty();
    }

    @Test
    void twoCallsInOneExpressionAreTwoCallSites() throws IOException {
        source("a/Service.java", SERVICE);
        source("a/Controller.java", """
                package a;
                public class Controller {
                    private Service service;
                    public void place(String id) {
                        service.validate(service.normalize(id));
                    }
                }
                """);

        CallGraph graph = build();

        assertThat(graph.callSites()).hasSize(2);
        assertThat(graph.callSites()).extracting(CallSite::callSiteId).doesNotHaveDuplicates();
    }

    @Test
    void externalLibraryCallsAreNotInSource() throws IOException {
        source("a/Util.java", """
                package a;
                import java.util.List;
                import java.util.Objects;
                public class Util {
                    private List<String> items;
                    public void add(Object input) {
                        Objects.requireNonNull(input);
                        items.add("x");
                    }
                }
                """);

        CallGraph graph = build();

        assertThat(graph.callSites()).isEmpty();
        assertThat(graph.unresolved()).extracting(UnresolvedCall::reason).containsOnly(Reason.NOT_IN_SOURCE);
        assertThat(graph.unresolved()).hasSize(2);
        assertThat(graph.diagnostics())
                .hasSize(2)
                .allSatisfy(d -> assertThat(d.kind()).isEqualTo(DiagnosticKind.CALL_UNRESOLVED));
    }

    @Test
    void callsInsideLambdaAreNotSupportedYet() throws IOException {
        source("a/Service.java", SERVICE);
        source("a/Batch.java", """
                package a;
                import java.util.List;
                public class Batch {
                    private Service service;
                    public void run(List<String> ids) {
                        ids.forEach(id -> service.validate(id));
                    }
                }
                """);

        CallGraph graph = build();

        assertThat(graph.callSites()).isEmpty();
        assertThat(graph.unresolved())
                .filteredOn(u -> u.expressionText().startsWith("service.validate"))
                .singleElement()
                .satisfies(u -> assertThat(u.reason()).isEqualTo(Reason.NOT_SUPPORTED_YET));
    }

    @Test
    void overloadsAreResolvedByArgumentTypeOrAmbiguous() throws IOException {
        source("a/Over.java", """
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
                """);

        CallGraph graph = build();

        assertThat(edges(graph)).containsExactly("call->a.Over#put(java.lang.String)", "call->a.Over#put(int)");
        assertThat(graph.unresolved())
                .filteredOn(u -> u.reason() == Reason.AMBIGUOUS)
                .singleElement()
                .satisfies(u -> assertThat(u.expressionText()).startsWith("put(unknown"));
    }

    @Test
    void varLocalVariableAndConstructorCallsAreResolved() throws IOException {
        source("a/Service.java", SERVICE);
        source("a/Task.java", """
                package a;
                public class Task {
                    private final String name;
                    public Task(String name) { this.name = name; }
                    public Task() { this("default"); }
                    public static void main(String[] args) {
                        var service = new Service();
                        service.go();
                        Task task = new Task("x");
                        task.toString();
                    }
                }
                """);

        CallGraph graph = build();

        assertThat(edges(graph))
                .contains(
                        "<init>->a.Task#<init>(java.lang.String)",
                        "main->a.Service#go()",
                        "main->a.Task#<init>(java.lang.String)");
        // Service は暗黙のコンストラクタ、toString は親クラス（Object）のもの
        assertThat(graph.unresolved()).extracting(UnresolvedCall::reason).containsOnly(Reason.NOT_IN_SOURCE);
    }
}
