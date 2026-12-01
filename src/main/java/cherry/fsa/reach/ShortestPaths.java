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

import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.MethodSignature;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 1つの機能の、各メソッドの距離と直前のメソッド（BR8.1）。
 *
 * <p>距離と直前のメソッドは、最初に加えたときに決まり、後から変えない（BR7.2 の手順 (3)）。経路は直前のメソッドを起点までたどって並べる。
 */
final class ShortestPaths {

    private final Map<MethodSignature, Integer> distances = new HashMap<>();
    private final Map<MethodSignature, MethodSignature> predecessors = new HashMap<>();

    /**
     * メソッドを加える。
     *
     * @param method メソッド
     * @param distance 起点からの距離
     * @param predecessor 直前のメソッド（起点なら null）
     * @return 初めて加えたなら true（すでにあれば何も変えずに false）
     */
    boolean add(MethodSignature method, int distance, @Nullable MethodSignature predecessor) {
        if (distances.containsKey(method)) {
            return false;
        }
        distances.put(method, distance);
        if (predecessor != null) {
            predecessors.put(method, predecessor);
        }
        return true;
    }

    /**
     * 到達したか。
     *
     * @param method メソッド
     * @return 到達していれば true
     */
    boolean contains(MethodSignature method) {
        return distances.containsKey(method);
    }

    /**
     * 起点からの距離。
     *
     * @param method メソッド
     * @return 到達していれば距離
     */
    Optional<Integer> distance(MethodSignature method) {
        return Optional.ofNullable(distances.get(method));
    }

    /**
     * 到達したメソッド。
     *
     * @return メソッドの集合
     */
    Set<MethodSignature> reached() {
        return Collections.unmodifiableSet(distances.keySet());
    }

    /**
     * 起点からメソッドまでの経路。
     *
     * @param method 到達したメソッド
     * @return 起点から始まり method で終わる並び
     */
    List<MethodSignature> path(MethodSignature method) {
        List<MethodSignature> path = new ArrayList<>();
        MethodSignature current = method;
        while (current != null) {
            path.add(current);
            if (path.size() > distances.size()) {
                throw new FsaInternalException("cycle in shortest path predecessors: " + method);
            }
            current = predecessors.get(current);
        }
        Collections.reverse(path);
        return path;
    }
}
