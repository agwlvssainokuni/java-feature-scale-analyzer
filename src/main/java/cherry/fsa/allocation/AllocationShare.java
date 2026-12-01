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

import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ShareKind;
import java.util.Comparator;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 按分の明細の1件（E6 の shares の1行）。
 *
 * @param target 行き先
 * @param signature メソッド内の行の分ならそのメソッド（メソッド外・未帰属・ファイル全体の分は null）
 * @param relativePath 行のあるファイル
 * @param lineScope どの行の分か
 * @param counts 行数（正確な分数）
 * @param shareKind 機能への分なら内訳の種類（枠への分は null）
 * @param matchedRuleId PLATFORM への分なら当てはまった基盤コードの規則の id（ほかは null。BR1）
 */
public record AllocationShare(
        AllocationTarget target,
        @Nullable MethodSignature signature,
        String relativePath,
        LineScope lineScope,
        FractionalCounts counts,
        @Nullable ShareKind shareKind,
        @Nullable String matchedRuleId) {

    /** どの行の分か。 */
    public enum LineScope {
        /** メソッドの中の行。 */
        IN_METHOD,
        /** ファイルのメソッド外の行（未帰属を除く）。 */
        OUTSIDE_METHOD,
        /** 未帰属の行。 */
        UNATTRIBUTED,
        /** ファイルのすべての行（解析不可のファイルと、ファイル単位の基盤）。 */
        WHOLE_FILE
    }

    /**
     * 明細の並び順：行き先・relativePath・シグネチャ（メソッドでない分が先）・行の範囲・規則の id の順（E6 の order。後の2つは同じ値の明細を決まった順にするため）。
     */
    public static final Comparator<AllocationShare> ORDER = Comparator.comparing(AllocationShare::target)
            .thenComparing(AllocationShare::relativePath)
            .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(AllocationShare::lineScope)
            .thenComparing(AllocationShare::matchedRuleId, Comparator.nullsFirst(Comparator.naturalOrder()));

    public AllocationShare {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(lineScope, "lineScope");
        Objects.requireNonNull(counts, "counts");
        if (target.isFeature() != (shareKind != null)) {
            throw new IllegalArgumentException("shareKind is required for a feature target and only for it");
        }
        boolean platform = !target.isFeature() && target.bucket() == Bucket.PLATFORM;
        if (platform != (matchedRuleId != null)) {
            throw new IllegalArgumentException("matchedRuleId is required for the PLATFORM bucket and only for it");
        }
        if ((lineScope == LineScope.IN_METHOD) != (signature != null)) {
            throw new IllegalArgumentException("signature is required for IN_METHOD lines and only for them");
        }
    }
}
