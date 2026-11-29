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
package cherry.fsa.allocation;

import cherry.fsa.core.FractionalCounts;
import java.util.Objects;

/**
 * 機能ごとの規模と内訳（BR5.1）。total = direct + allocated + implicit を code・comment・blank のそれぞれで満たす。
 *
 * @param featureId 機能の ID
 * @param total 機能の規模
 * @param direct 直接到達の分（ENTRY_POINT・DIRECT で、その機能だけに入ったメソッドの行）
 * @param allocated 按分で受け取った分（複数の機能に分けた ENTRY_POINT・DIRECT の行と、メソッド外の行）
 * @param implicit 暗黙の紐づけの分（IMPLICIT_CLASS_FALLBACK のメソッドから受け取った行）
 * @param reachedMethodCount その機能が到達したメソッドの数（基盤に当てはまったメソッドも数える。到達は変えないため）
 */
public record FeatureTotals(
        String featureId,
        FractionalCounts total,
        FractionalCounts direct,
        FractionalCounts allocated,
        FractionalCounts implicit,
        int reachedMethodCount) {

    public FeatureTotals {
        Objects.requireNonNull(featureId, "featureId");
        Objects.requireNonNull(total, "total");
        Objects.requireNonNull(direct, "direct");
        Objects.requireNonNull(allocated, "allocated");
        Objects.requireNonNull(implicit, "implicit");
        if (reachedMethodCount < 0) {
            throw new IllegalArgumentException("reachedMethodCount must not be negative: " + reachedMethodCount);
        }
    }

    /**
     * すべて 0 の機能。
     *
     * @param featureId 機能の ID
     * @return すべて 0 で、到達したメソッドもない機能の合計
     */
    public static FeatureTotals zero(String featureId) {
        return new FeatureTotals(
                featureId,
                FractionalCounts.ZERO,
                FractionalCounts.ZERO,
                FractionalCounts.ZERO,
                FractionalCounts.ZERO,
                0);
    }
}
