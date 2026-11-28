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
 * 機能ごとの規模と内訳（BR8.6）。total = direct + allocated + implicit。
 *
 * @param total 機能の規模
 * @param direct 直接到達の分
 * @param allocated 按分で受け取った分
 * @param implicit 暗黙の紐づけの分（u1 では常に 0）
 */
public record FeatureTotals(
        FractionalCounts total, FractionalCounts direct, FractionalCounts allocated, FractionalCounts implicit) {

    /** すべて 0。 */
    public static final FeatureTotals ZERO = new FeatureTotals(
            FractionalCounts.ZERO, FractionalCounts.ZERO, FractionalCounts.ZERO, FractionalCounts.ZERO);

    public FeatureTotals {
        Objects.requireNonNull(total, "total");
        Objects.requireNonNull(direct, "direct");
        Objects.requireNonNull(allocated, "allocated");
        Objects.requireNonNull(implicit, "implicit");
    }
}
