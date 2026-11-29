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

import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ReachKind;
import java.util.List;
import java.util.Objects;

/**
 * 機能とメソッドの組ごとの到達（持ち主：ReachabilityAnalyzer）。
 *
 * @param featureId 機能の ID
 * @param signature 到達したメソッド（ソースのメソッド。合成のメソッドは含まない）
 * @param reachKind 到達の種別（BR7.3）
 * @param callCount その機能が到達した呼び出し元の中の、このメソッドへの呼び出し箇所の数（BR2.2）
 * @param shortestPath 起点からの最短経路（起点から始まり signature で終わる。途中に合成のメソッドが入ることがある。u3 で追加、BR8.1）
 */
public record FeatureReach(
        String featureId,
        MethodSignature signature,
        ReachKind reachKind,
        int callCount,
        List<MethodSignature> shortestPath) {

    public FeatureReach {
        Objects.requireNonNull(featureId, "featureId");
        Objects.requireNonNull(signature, "signature");
        Objects.requireNonNull(reachKind, "reachKind");
        if (callCount < 0) {
            throw new IllegalArgumentException("callCount must not be negative: " + callCount);
        }
        shortestPath = List.copyOf(shortestPath);
        if (shortestPath.isEmpty() || !shortestPath.getLast().equals(signature)) {
            throw new IllegalArgumentException("shortestPath must end with the signature: " + signature);
        }
    }

    /**
     * u1 の形（最短経路はそのメソッド1つ）で作る。テストの偽物などに使う。
     *
     * @param featureId 機能の ID
     * @param signature 到達したメソッド
     * @param reachKind 到達の種別
     * @param callCount 呼び出しの回数
     */
    public FeatureReach(String featureId, MethodSignature signature, ReachKind reachKind, int callCount) {
        this(featureId, signature, reachKind, callCount, List.of(signature));
    }
}
