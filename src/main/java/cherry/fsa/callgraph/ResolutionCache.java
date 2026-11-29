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

import cherry.fsa.core.MethodSignature;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 上書きの判定の結果を貯める表（BR10.1、NFR1.3、security-design.md 5）。
 *
 * <p>貯めるのは「型 → 子の型の一覧」と「(受け手の型, メソッドの宣言) → 実際に動くメソッドの一覧」だけ。型の名前の解決の結果は {@code CombinedTypeSolver}
 * の表に任せ、ここでは持たない。求めた回数を数え、同じものを二度求めていないことをテストで確かめる。
 */
final class ResolutionCache {

    /**
     * 呼び出し先を広げる鍵。
     *
     * @param receiverType 受け手の型
     * @param method 呼び出したメソッドの宣言
     */
    record DispatchKey(String receiverType, MethodSignature method) {}

    private final Map<String, List<String>> subtypes = new HashMap<>();
    private final Map<DispatchKey, List<MethodSignature>> targets = new HashMap<>();
    private int subtypeComputations;
    private int targetComputations;

    /**
     * 型の子の型の一覧。
     *
     * @param type 型の FQCN
     * @param compute 貯めていなければ求める関数
     * @return 子の型の一覧
     */
    List<String> subtypes(String type, Function<String, List<String>> compute) {
        List<String> cached = subtypes.get(type);
        if (cached == null) {
            subtypeComputations++;
            cached = List.copyOf(compute.apply(type));
            subtypes.put(type, cached);
        }
        return cached;
    }

    /**
     * 受け手の型とメソッドの宣言に対する、実際に動くメソッドの一覧。
     *
     * @param key 鍵
     * @param compute 貯めていなければ求める関数
     * @return 実際に動くメソッドの一覧
     */
    List<MethodSignature> targets(DispatchKey key, Supplier<List<MethodSignature>> compute) {
        List<MethodSignature> cached = targets.get(key);
        if (cached == null) {
            targetComputations++;
            cached = List.copyOf(compute.get());
            targets.put(key, cached);
        }
        return cached;
    }

    /**
     * 子の型の一覧を求めた回数（テストで使う）。
     *
     * @return 回数
     */
    int subtypeComputations() {
        return subtypeComputations;
    }

    /**
     * 実際に動くメソッドの一覧を求めた回数（テストで使う）。
     *
     * @return 回数
     */
    int targetComputations() {
        return targetComputations;
    }
}
