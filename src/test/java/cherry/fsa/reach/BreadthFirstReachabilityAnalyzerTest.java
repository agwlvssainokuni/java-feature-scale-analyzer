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
package cherry.fsa.reach;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ReachKind;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class BreadthFirstReachabilityAnalyzerTest {

    private final ReachabilityAnalyzer analyzer = new BreadthFirstReachabilityAnalyzer();

    private final List<MethodUnit> methods = new ArrayList<>();
    private final List<CallSite> sites = new ArrayList<>();
    private final List<MethodSignature> synthetic = new ArrayList<>();
    private final List<TypeUnit> types = new ArrayList<>();
    private int nextLine = 1;

    private MethodSignature method(String name) {
        return method("a.C", name, ImplicitRole.NORMAL);
    }

    private MethodSignature method(String type, String name, ImplicitRole role) {
        MethodSignature signature = new MethodSignature(type, name, List.of());
        methods.add(new MethodUnit(
                signature,
                type,
                "a/C.java",
                1,
                1,
                new LineCounts(1, 0, 0),
                List.of(),
                role,
                signature.isConstructor() ? MethodUnit.Kind.CONSTRUCTOR : MethodUnit.Kind.METHOD,
                true,
                false));
        return signature;
    }

    private MethodSignature clinit(String type) {
        MethodSignature signature = new MethodSignature(type, "<clinit>", List.of());
        synthetic.add(signature);
        return signature;
    }

    private void type(String fqcn, TypeUnit.Kind kind, String... supertypes) {
        types.add(new TypeUnit(fqcn, "a/C.java", kind, List.of(), List.of(supertypes), false, false, null));
    }

    private static List<String> path(ReachResult result, String featureId, MethodSignature signature) {
        return reach(result, featureId, signature).orElseThrow().shortestPath().stream()
                .map(MethodSignature::text)
                .toList();
    }

    private void call(MethodSignature caller, MethodSignature callee) {
        int line = nextLine++;
        sites.add(new CallSite(CallSite.idOf("a/C.java", line, 1), caller, callee, "a/C.java", line, 1, 1));
    }

    private static FeatureDefinition feature(String id, String... selectors) {
        return new FeatureDefinition(
                id, null, List.of(selectors).stream().map(MethodSelector::parse).toList());
    }

    private ReachResult analyze(FeatureDefinition... features) {
        StructureResult structure = new StructureResult(List.of(), methods, types, ParsedSources.empty(), List.of());
        return analyzer.analyze(new CallGraph(sites, List.of(), synthetic, 0, List.of()), structure, List.of(features));
    }

    private static Optional<FeatureReach> reach(ReachResult result, String featureId, MethodSignature signature) {
        return result.reaches().stream()
                .filter(r -> r.featureId().equals(featureId) && r.signature().equals(signature))
                .findFirst();
    }

    @Test
    void reachesDirectAndTransitiveCallees() {
        MethodSignature entry = method("entry");
        MethodSignature middle = method("middle");
        MethodSignature leaf = method("leaf");
        call(entry, middle);
        call(middle, leaf);

        ReachResult result = analyze(feature("F1", "a.C#entry()"));

        assertThat(reach(result, "F1", entry))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.ENTRY_POINT));
        assertThat(reach(result, "F1", middle))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.DIRECT));
        assertThat(reach(result, "F1", leaf)).isPresent();
        assertThat(result.unreachedMethods()).isEmpty();
    }

    @Test
    @Timeout(5)
    void mutuallyRecursiveMethodsTerminate() {
        MethodSignature entry = method("entry");
        MethodSignature ping = method("ping");
        MethodSignature pong = method("pong");
        call(entry, ping);
        call(ping, pong);
        call(pong, ping);

        ReachResult result = analyze(feature("F1", "a.C#entry"));

        assertThat(result.reaches()).hasSize(3);
    }

    @Test
    void calledEntryPointStaysEntryPoint() {
        MethodSignature first = method("first");
        MethodSignature second = method("second");
        call(first, second);

        ReachResult result = analyze(feature("F1", "a.C#first()", "a.C#second()"));

        assertThat(reach(result, "F1", second)).hasValueSatisfying(r -> {
            assertThat(r.reachKind()).isEqualTo(ReachKind.ENTRY_POINT);
            assertThat(r.callCount()).isEqualTo(1);
        });
    }

    @Test
    void callCountCountsCallSitesFromReachedCallers() {
        MethodSignature entry = method("entry");
        MethodSignature target = method("target");
        MethodSignature outsider = method("outsider");
        call(entry, target);
        call(entry, target);
        call(outsider, target);

        ReachResult result = analyze(feature("F1", "a.C#entry()"));

        assertThat(reach(result, "F1", target))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(2));
        assertThat(reach(result, "F1", entry))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isZero());
    }

    @Test
    void methodsCalledFromNowhereAreUnreached() {
        MethodSignature entry = method("entry");
        MethodSignature legacy = method("legacyExport");

        ReachResult result = analyze(feature("F1", "a.C#entry()"));

        assertThat(result.unreachedMethods()).containsExactly(legacy);
        assertThat(reach(result, "F1", legacy)).isEmpty();
        assertThat(reach(result, "F1", entry)).isPresent();
    }

    @Test
    void oneEntryPointForTwoFeatures() {
        MethodSignature entry = method("entry");
        MethodSignature shared = method("shared");
        call(entry, shared);

        ReachResult result = analyze(feature("F2", "a.C#entry()"), feature("F1", "a.C#entry"));

        assertThat(result.reaches())
                .extracting(r -> r.featureId() + ":" + r.signature().name())
                .containsExactly("F1:entry", "F1:shared", "F2:entry", "F2:shared");
    }

    @Test
    void entryPointMatchingNothingReachesNothing() {
        method("entry");

        ReachResult result = analyze(feature("F1", "a.C#missing"));

        assertThat(result.reaches()).isEmpty();
        assertThat(result.unreachedMethods()).hasSize(1);
    }

    @Test
    void injectConstructorAndGetterWithoutCallersAreLinkedToTheFeature() {
        // FR3.8 の1つめの受け入れ基準：機能 F が OrderService#place に到達し、呼び出し元のない DI コンストラクタと getter は F に紐づく
        MethodSignature entry = method("a.Controller", "order", ImplicitRole.ENTRY_POINT);
        MethodSignature place = method("a.OrderService", "place", ImplicitRole.NORMAL);
        MethodSignature constructor = method("a.OrderService", "<init>", ImplicitRole.INJECT_CONSTRUCTOR);
        MethodSignature getter = method("a.OrderService", "getName", ImplicitRole.GETTER_SETTER);
        call(entry, place);

        ReachResult result = analyze(feature("F", "a.Controller#order()"));

        assertThat(reach(result, "F", constructor)).hasValueSatisfying(r -> {
            assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK);
            assertThat(r.callCount()).isZero();
        });
        assertThat(reach(result, "F", getter))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        assertThat(path(result, "F", getter))
                .containsExactly("a.Controller#order()", "a.OrderService#place()", "a.OrderService#getName()");
        assertThat(result.unreachedMethods()).isEmpty();
    }

    @Test
    void getterOfAClassNoFeatureReachesIsUnreached() {
        // FR3.8 の2つめの受け入れ基準
        MethodSignature entry = method("a.Controller", "order", ImplicitRole.ENTRY_POINT);
        MethodSignature lonely = method("a.Report", "getTitle", ImplicitRole.GETTER_SETTER);

        ReachResult result = analyze(feature("F", "a.Controller#order()"));

        assertThat(result.unreachedMethods()).containsExactly(lonely);
        assertThat(reach(result, "F", entry)).isPresent();
    }

    @Test
    void getterWithACallerIsNotLinkedButSelfRecursionDoesNotCount() {
        MethodSignature entry = method("a.Controller", "order", ImplicitRole.ENTRY_POINT);
        MethodSignature place = method("a.OrderService", "place", ImplicitRole.NORMAL);
        MethodSignature called = method("a.OrderService", "getId", ImplicitRole.GETTER_SETTER);
        MethodSignature recursive = method("a.OrderService", "getNext", ImplicitRole.GETTER_SETTER);
        MethodSignature outsider = method("a.Batch", "run", ImplicitRole.NORMAL);
        call(entry, place);
        call(outsider, called);
        call(recursive, recursive);

        ReachResult result = analyze(feature("F", "a.Controller#order()"));

        assertThat(reach(result, "F", called)).isEmpty();
        assertThat(reach(result, "F", recursive))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        // 紐づけたメソッドの中の自分への呼び出しも数える
        assertThat(reach(result, "F", recursive))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(1));
    }

    @Test
    void linkedMethodsAreTraversedAndLinkingRepeatsUntilNothingIsAdded() {
        MethodSignature entry = method("a.Controller", "order", ImplicitRole.ENTRY_POINT);
        MethodSignature place = method("a.OrderService", "place", ImplicitRole.NORMAL);
        MethodSignature setter = method("a.OrderService", "setRepository", ImplicitRole.GETTER_SETTER);
        MethodSignature save = method("a.Repository", "save", ImplicitRole.NORMAL);
        MethodSignature repositoryConstructor = method("a.Repository", "<init>", ImplicitRole.INJECT_CONSTRUCTOR);
        call(entry, place);
        call(setter, save);

        ReachResult result = analyze(feature("F", "a.Controller#order()"));

        assertThat(reach(result, "F", save))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.DIRECT));
        assertThat(reach(result, "F", repositoryConstructor))
                .hasValueSatisfying(r -> assertThat(r.reachKind()).isEqualTo(ReachKind.IMPLICIT_CLASS_FALLBACK));
        assertThat(path(result, "F", repositoryConstructor))
                .containsExactly(
                        "a.Controller#order()",
                        "a.OrderService#place()",
                        "a.OrderService#setRepository()",
                        "a.Repository#save()",
                        "a.Repository#<init>()");
    }

    @Test
    void shortestPathPrefersTheLexicographicallySmallerCaller() {
        // FR3.10：E → A → C と E → B → C なら、C の最短経路は E → A → C
        MethodSignature e = method("e");
        MethodSignature b = method("b");
        MethodSignature a = method("a");
        MethodSignature c = method("c");
        MethodSignature d = method("d");
        call(e, b);
        call(e, a);
        call(b, c);
        call(a, c);
        call(c, d);

        ReachResult result = analyze(feature("F", "a.C#e()"));

        assertThat(path(result, "F", c)).containsExactly("a.C#e()", "a.C#a()", "a.C#c()");
        assertThat(path(result, "F", d)).containsExactly("a.C#e()", "a.C#a()", "a.C#c()", "a.C#d()");
        assertThat(path(result, "F", e)).containsExactly("a.C#e()");
    }

    @Test
    void entryPointThatIsAlsoCalledIsEntryPointWithAPathOfItself() {
        // FR3.9
        MethodSignature first = method("first");
        MethodSignature second = method("second");
        call(first, second);

        ReachResult result = analyze(feature("F", "a.C#first()", "a.C#second()"));

        assertThat(reach(result, "F", second)).hasValueSatisfying(r -> {
            assertThat(r.reachKind()).isEqualTo(ReachKind.ENTRY_POINT);
            assertThat(r.shortestPath()).containsExactly(second);
        });
    }

    @Test
    void staticInitializerIsReachedThroughTheClassMembers() {
        // BR3.4 の例：E → X#m → X#<clinit>() → Y#n で、Y#n の距離は 3
        MethodSignature e = method("a.E", "e", ImplicitRole.ENTRY_POINT);
        MethodSignature m = method("a.X", "m", ImplicitRole.NORMAL);
        MethodSignature x = clinit("a.X");
        MethodSignature n = method("a.Y", "n", ImplicitRole.NORMAL);
        call(e, m);
        call(x, n);

        ReachResult result = analyze(feature("F", "a.E#e()"));

        assertThat(path(result, "F", n)).containsExactly("a.E#e()", "a.X#m()", "a.X#<clinit>()", "a.Y#n()");
        assertThat(result.reaches()).extracting(FeatureReach::signature).doesNotContain(x);
        assertThat(reach(result, "F", n))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(1));
    }

    @Test
    void staticInitializerOfTheParentClassFollows() {
        type("a.P", TypeUnit.Kind.CLASS);
        type("a.I", TypeUnit.Kind.INTERFACE);
        type("a.X", TypeUnit.Kind.CLASS, "a.P", "a.I");
        MethodSignature e = method("a.E", "e", ImplicitRole.ENTRY_POINT);
        MethodSignature m = method("a.X", "m", ImplicitRole.NORMAL);
        clinit("a.X");
        clinit("a.P");
        MethodSignature interfaceInit = clinit("a.I");
        MethodSignature k = method("a.K", "k", ImplicitRole.NORMAL);
        MethodSignature never = method("a.K", "never", ImplicitRole.NORMAL);
        call(new MethodSignature("a.P", "<clinit>", List.of()), k);
        call(interfaceInit, never);
        call(e, m);

        ReachResult result = analyze(feature("F", "a.E#e()"));

        assertThat(path(result, "F", k))
                .containsExactly("a.E#e()", "a.X#m()", "a.X#<clinit>()", "a.P#<clinit>()", "a.K#k()");
        assertThat(result.unreachedMethods()).containsExactly(never);
    }

    @Test
    void multipleEntryPointsAreAllDistanceZero() {
        MethodSignature one = method("one");
        MethodSignature two = method("two");
        MethodSignature shared = method("shared");
        call(two, shared);
        call(one, shared);

        ReachResult result = analyze(feature("F", "a.C#one()", "a.C#two()"));

        assertThat(path(result, "F", shared)).containsExactly("a.C#one()", "a.C#shared()");
        assertThat(reach(result, "F", shared))
                .hasValueSatisfying(r -> assertThat(r.callCount()).isEqualTo(2));
    }
}
