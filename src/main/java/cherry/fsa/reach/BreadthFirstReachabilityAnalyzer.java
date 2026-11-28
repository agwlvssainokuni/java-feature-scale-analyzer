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

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.callgraph.CallSite;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ReachKind;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 幅優先の到達の解析（BR7.1〜BR7.4）。辿ったメソッドは再び辿らないため、再帰・循環でも終わる。
 *
 * <p>見つからない起点の警告（BR5.4）は Cli が出す（code-generation-plan.md Step 5）。
 */
final class BreadthFirstReachabilityAnalyzer implements ReachabilityAnalyzer {

    private static final Logger LOG = LoggerFactory.getLogger(BreadthFirstReachabilityAnalyzer.class);

    @Override
    public ReachResult analyze(CallGraph callGraph, StructureResult structure, List<FeatureDefinition> features) {
        Map<MethodSignature, List<CallSite>> outgoing = new TreeMap<>();
        for (CallSite site : callGraph.callSites()) {
            outgoing.computeIfAbsent(site.caller(), k -> new ArrayList<>()).add(site);
        }
        Set<MethodSignature> allMethods = new TreeSet<>();
        for (MethodUnit method : structure.methods()) {
            allMethods.add(method.signature());
        }

        List<FeatureReach> reaches = new ArrayList<>();
        Set<MethodSignature> reachedByAny = new TreeSet<>();
        for (FeatureDefinition feature : features) {
            Set<MethodSignature> entries = new TreeSet<>();
            for (MethodSelector selector : feature.entrypoints()) {
                for (MethodSignature signature : allMethods) {
                    if (selector.matches(signature)) {
                        entries.add(signature);
                    }
                }
            }
            // BR7.1：起点の集合から幅優先で辿る
            Set<MethodSignature> reached = new TreeSet<>(entries);
            Deque<MethodSignature> queue = new ArrayDeque<>(entries);
            while (!queue.isEmpty()) {
                MethodSignature current = queue.removeFirst();
                for (CallSite site : outgoing.getOrDefault(current, List.of())) {
                    if (reached.add(site.callee())) {
                        queue.addLast(site.callee());
                    }
                }
            }
            // BR7.3：その機能が到達した呼び出し元の中の呼び出し箇所の数
            Map<MethodSignature, Integer> callCounts = new TreeMap<>();
            for (MethodSignature from : reached) {
                for (CallSite site : outgoing.getOrDefault(from, List.of())) {
                    callCounts.merge(site.callee(), 1, Integer::sum);
                }
            }
            for (MethodSignature signature : reached) {
                // BR7.2：起点なら（呼ばれていても）ENTRY_POINT、それ以外は DIRECT
                ReachKind kind = entries.contains(signature) ? ReachKind.ENTRY_POINT : ReachKind.DIRECT;
                reaches.add(
                        new FeatureReach(feature.featureId(), signature, kind, callCounts.getOrDefault(signature, 0)));
            }
            reachedByAny.addAll(reached);
            LOG.debug(
                    "feature {}: {} entry points, {} reached methods",
                    feature.featureId(),
                    entries.size(),
                    reached.size());
        }
        reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature));

        // BR7.4：どの機能からも到達しないメソッド
        List<MethodSignature> unreached = new ArrayList<>();
        for (MethodSignature signature : allMethods) {
            if (!reachedByAny.contains(signature)) {
                unreached.add(signature);
            }
        }
        return new ReachResult(reaches, unreached, List.of());
    }
}
