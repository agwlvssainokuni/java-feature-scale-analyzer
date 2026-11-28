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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class BreadthFirstReachabilityAnalyzerTest {

    private final ReachabilityAnalyzer analyzer = new BreadthFirstReachabilityAnalyzer();

    private final List<MethodUnit> methods = new ArrayList<>();
    private final List<CallSite> sites = new ArrayList<>();
    private int nextLine = 1;

    private MethodSignature method(String name) {
        MethodSignature signature = new MethodSignature("a.C", name, List.of());
        methods.add(new MethodUnit(
                signature, "a.C", "a/C.java", 1, 1, new LineCounts(1, 0, 0), List.of(), ImplicitRole.NORMAL));
        return signature;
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
        StructureResult structure =
                new StructureResult(List.of(), methods, List.of(), ParsedSources.empty(), List.of());
        return analyzer.analyze(new CallGraph(sites, List.of(), List.of()), structure, List.of(features));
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
}
