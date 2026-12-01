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
import cherry.fsa.reach.ImplicitLinker.Link;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 幅優先の到達の解析（BR7・BR8・BR2.2・BR3.4、functional-spec.md WF2）。
 *
 * <p>グラフの「呼び出し元 → 呼び出し箇所」の対応表を1回だけ作り、全機能で使い回す（BR10.1）。機能ごとに、距離とシグネチャの辞書順に並べた待ち行列で辿る（同じ距離はシグネチャの辞書順に処理するので、直前のメソッドは
 * 「距離が1つ少ない呼び出し元のうちシグネチャの辞書順で最小のもの」になる。BR8.1）。クラス X のメンバー（合成を含む）から {@code X#<clinit>()} への辺と、{@code
 * X#<clinit>()} から親のクラスの {@code <clinit>()} への辺があるものとして辿る（BR3.4）。幅優先が終わったら暗黙の紐づけ（BR7.2）を加えて続け、増えなくなるまで繰り返す。辿ったメソッドは再び辿らないため、再帰・循環でも終わる。
 *
 * <p>見つからない起点の警告（ENTRYPOINT_NOT_FOUND）は Cli が出す。
 */
final class BreadthFirstReachabilityAnalyzer implements ReachabilityAnalyzer {

    private static final Logger LOG = LoggerFactory.getLogger(BreadthFirstReachabilityAnalyzer.class);

    /** static の初期化の名前（CallGraph の合成のメソッド）。 */
    static final String CLINIT = "<clinit>";

    /** 待ち行列の1つ。 */
    private record Queued(int distance, MethodSignature method) {}

    private static final Comparator<Queued> ORDER =
            Comparator.comparingInt(Queued::distance).thenComparing(Queued::method);

    @Override
    public ReachResult analyze(CallGraph callGraph, StructureResult structure, List<FeatureDefinition> features) {
        Graph graph = new Graph(callGraph, structure);
        ImplicitLinker linker = new ImplicitLinker(structure.methods(), callGraph.callSites());

        List<FeatureReach> reaches = new ArrayList<>();
        Set<MethodSignature> reachedByAny = new HashSet<>();
        for (FeatureDefinition feature : features) {
            Set<MethodSignature> entries = new TreeSet<>();
            for (MethodSelector selector : feature.entrypoints()) {
                for (MethodSignature signature : graph.sourceMethods) {
                    if (selector.matches(signature)) {
                        entries.add(signature);
                    }
                }
            }
            ShortestPaths paths = new ShortestPaths();
            Map<MethodSignature, ReachKind> kinds = new HashMap<>();
            PriorityQueue<Queued> queue = new PriorityQueue<>(ORDER);
            for (MethodSignature entry : entries) {
                paths.add(entry, 0, null);
                kinds.put(entry, ReachKind.ENTRY_POINT);
                queue.add(new Queued(0, entry));
            }
            // (1) 幅優先を最後まで行う → (2) 紐づけを一度に加える → (3) 加えたものから続ける、を増えなくなるまで
            while (true) {
                traverse(graph, paths, kinds, queue);
                List<Link> links = linker.next(paths, kinds);
                if (links.isEmpty()) {
                    break;
                }
                for (Link link : links) {
                    paths.add(link.method(), link.distance(), link.predecessor());
                    kinds.put(link.method(), ReachKind.IMPLICIT_CLASS_FALLBACK);
                    queue.add(new Queued(link.distance(), link.method()));
                }
            }
            // BR2.2：その機能が到達した呼び出し元（合成・紐づけを含む）の中の、呼び出し箇所の数
            Map<MethodSignature, Integer> callCounts = new HashMap<>();
            for (MethodSignature from : paths.reached()) {
                for (CallSite site : graph.outgoing.getOrDefault(from, List.of())) {
                    callCounts.merge(site.callee(), 1, Integer::sum);
                }
            }
            for (MethodSignature signature : paths.reached()) {
                if (!graph.sourceMethods.contains(signature)) {
                    continue; // 合成のメソッドは行を持たないので出さない（BR3.4）
                }
                // 到達したメソッドには、paths に足すときに必ず kinds も入れてある
                reaches.add(new FeatureReach(
                        feature.featureId(),
                        signature,
                        Objects.requireNonNull(kinds.get(signature)),
                        callCounts.getOrDefault(signature, 0),
                        paths.path(signature)));
                reachedByAny.add(signature);
            }
            LOG.debug(
                    "feature {}: {} entry points, {} reached methods",
                    feature.featureId(),
                    entries.size(),
                    paths.reached().size());
        }
        reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature));

        // BR7.4：どの機能からも到達しないメソッド
        List<MethodSignature> unreached = new ArrayList<>();
        for (MethodSignature signature : graph.sourceMethods) {
            if (!reachedByAny.contains(signature)) {
                unreached.add(signature);
            }
        }
        return new ReachResult(reaches, unreached, List.of());
    }

    /** 待ち行列が空になるまで辿る。新たに到達したメソッドは DIRECT。 */
    private static void traverse(
            Graph graph, ShortestPaths paths, Map<MethodSignature, ReachKind> kinds, PriorityQueue<Queued> queue) {
        while (!queue.isEmpty()) {
            Queued current = queue.poll();
            for (MethodSignature next : graph.next(current.method())) {
                if (paths.add(next, current.distance() + 1, current.method())) {
                    kinds.put(next, ReachKind.DIRECT);
                    queue.add(new Queued(current.distance() + 1, next));
                }
            }
        }
    }

    /** 全機能で使い回すグラフの表。 */
    private static final class Graph {

        /** ソースのメソッド（合成を除く。シグネチャの辞書順）。 */
        final Set<MethodSignature> sourceMethods = new TreeSet<>();

        /** 呼び出し元 → 呼び出し箇所。 */
        final Map<MethodSignature, List<CallSite>> outgoing = new HashMap<>();

        /** 呼び出し元 → 辿る先（呼び出し先と <clinit> の辺。シグネチャの辞書順）。 */
        private final Map<MethodSignature, List<MethodSignature>> next = new HashMap<>();

        /** 型 → {@code <clinit>()}。 */
        private final Map<String, MethodSignature> initializers = new HashMap<>();

        /** 型 → 親のクラス（ソースのクラス）。 */
        private final Map<String, String> superclasses = new HashMap<>();

        Graph(CallGraph callGraph, StructureResult structure) {
            for (MethodUnit method : structure.methods()) {
                sourceMethods.add(method.signature());
            }
            for (CallSite site : callGraph.callSites()) {
                outgoing.computeIfAbsent(site.caller(), k -> new ArrayList<>()).add(site);
            }
            for (MethodSignature synthetic : callGraph.syntheticMethods()) {
                if (synthetic.name().equals(CLINIT)) {
                    initializers.put(synthetic.declaringType(), synthetic);
                }
            }
            Map<String, TypeUnit> types = new TreeMap<>();
            for (TypeUnit type : structure.types()) {
                types.put(type.fqcn(), type);
            }
            for (TypeUnit type : structure.types()) {
                // 親のクラス：extends は supertypes の先頭（構造の解析の TypeCollector）。インターフェースは含めない
                if ((type.kind() == TypeUnit.Kind.CLASS || type.kind() == TypeUnit.Kind.ENUM_CONSTANT_BODY)
                        && !type.supertypes().isEmpty()) {
                    TypeUnit parent = types.get(type.supertypes().getFirst());
                    if (parent != null
                            && parent.kind() != TypeUnit.Kind.INTERFACE
                            && parent.kind() != TypeUnit.Kind.ANNOTATION) {
                        superclasses.put(type.fqcn(), parent.fqcn());
                    }
                }
            }
        }

        /** 辿る先：呼び出し先と、BR3.4 の {@code <clinit>()} の辺。 */
        List<MethodSignature> next(MethodSignature method) {
            return next.computeIfAbsent(method, m -> {
                Set<MethodSignature> targets = new TreeSet<>();
                for (CallSite site : outgoing.getOrDefault(m, List.of())) {
                    targets.add(site.callee());
                }
                String type = m.declaringType();
                if (m.name().equals(CLINIT)) {
                    // クラスの初期化は親から行われる
                    String parent = superclasses.get(type);
                    if (parent != null && initializers.containsKey(parent)) {
                        targets.add(initializers.get(parent));
                    }
                } else if (initializers.containsKey(type)) {
                    targets.add(initializers.get(type));
                }
                return List.copyOf(targets);
            });
        }
    }
}
