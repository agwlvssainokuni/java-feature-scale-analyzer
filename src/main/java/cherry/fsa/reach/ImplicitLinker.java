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

import cherry.fsa.callgraph.CallSite;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ReachKind;
import cherry.fsa.structure.MethodUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 暗黙の紐づけ（BR7.2、FR3.8）。
 *
 * <p>呼び出し元がない（自分自身からの呼び出しを除き、グラフの中にそのメソッドを呼び出し先とする呼び出し箇所が1つもない）GETTER_SETTER と INJECT_CONSTRUCTOR
 * を、同じクラス（declaringType が同じ型。入れ子の型は別）のほかのメソッド（合成を除く）に ENTRY_POINT か DIRECT で到達した機能へ紐づける。候補はグラフ全体で1回だけ決める。
 */
final class ImplicitLinker {

    /**
     * 1回の手順 (2) で加えるメソッド。
     *
     * @param method 紐づけるメソッド
     * @param distance 距離（同じクラスの到達したメソッドの最小の距離 + 1）
     * @param predecessor 直前のメソッド（その最小の距離のメソッドのうちシグネチャの辞書順で最小のもの）
     */
    record Link(MethodSignature method, int distance, MethodSignature predecessor) {}

    /** 型 → 紐づけの候補（シグネチャの辞書順）。 */
    private final Map<String, List<MethodSignature>> candidatesByType = new TreeMap<>();

    /** 型 → その型のメソッド（合成を除く）。 */
    private final Map<String, List<MethodSignature>> methodsByType = new HashMap<>();

    /**
     * 候補を決める。
     *
     * @param methods ソースのメソッド
     * @param callSites グラフの呼び出し箇所
     */
    ImplicitLinker(List<MethodUnit> methods, List<CallSite> callSites) {
        Set<MethodSignature> called = new HashSet<>();
        for (CallSite site : callSites) {
            if (!site.caller().equals(site.callee())) {
                called.add(site.callee());
            }
        }
        Map<String, Set<MethodSignature>> candidates = new TreeMap<>();
        for (MethodUnit method : methods) {
            methodsByType
                    .computeIfAbsent(method.declaringType(), k -> new ArrayList<>())
                    .add(method.signature());
            boolean implicit = method.implicitRole() == ImplicitRole.GETTER_SETTER
                    || method.implicitRole() == ImplicitRole.INJECT_CONSTRUCTOR;
            if (implicit && !called.contains(method.signature())) {
                candidates
                        .computeIfAbsent(method.declaringType(), k -> new TreeSet<>())
                        .add(method.signature());
            }
        }
        candidates.forEach((type, set) -> candidatesByType.put(type, List.copyOf(set)));
    }

    /**
     * 手順 (2)：この機能で今紐づけるメソッドを、シグネチャの辞書順に決める（距離と直前のメソッドは、加える前の状態から一度に決める）。
     *
     * @param paths この機能の距離と直前のメソッド
     * @param kinds この機能の到達の種別
     * @return 加えるメソッド（なければ空）
     */
    List<Link> next(ShortestPaths paths, Map<MethodSignature, ReachKind> kinds) {
        List<Link> links = new ArrayList<>();
        for (Map.Entry<String, List<MethodSignature>> entry : candidatesByType.entrySet()) {
            List<MethodSignature> pending =
                    entry.getValue().stream().filter(m -> !paths.contains(m)).toList();
            if (pending.isEmpty()) {
                continue;
            }
            Integer best = null;
            MethodSignature predecessor = null;
            for (MethodSignature other : methodsByType.getOrDefault(entry.getKey(), List.of())) {
                ReachKind kind = kinds.get(other);
                if (kind != ReachKind.ENTRY_POINT && kind != ReachKind.DIRECT) {
                    continue;
                }
                int distance = paths.distance(other).orElseThrow();
                // best と predecessor は同時に入るので、best があれば predecessor もある
                if (best == null
                        || distance < best
                        || (distance == best && other.compareTo(Objects.requireNonNull(predecessor)) < 0)) {
                    best = distance;
                    predecessor = other;
                }
            }
            if (best == null) {
                continue; // どの機能もそのクラスに到達しなければ未到達（FR3.8 の2つめの受け入れ基準）
            }
            MethodSignature from = Objects.requireNonNull(predecessor);
            for (MethodSignature method : pending) {
                links.add(new Link(method, best + 1, from));
            }
        }
        links.sort((a, b) -> a.method().compareTo(b.method()));
        return links;
    }
}
