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
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ShareKind;
import java.util.Comparator;
import java.util.Objects;

/**
 * 按分の明細の1件。
 *
 * @param target 行き先
 * @param signature メソッド内の行の分ならそのメソッド（メソッド外・未帰属・解析不可の分は null）
 * @param relativePath 行のあるファイル
 * @param counts 行数（正確な分数）
 * @param shareKind 機能への分なら内訳の種類（枠への分は null）
 */
public record AllocationShare(
        AllocationTarget target,
        MethodSignature signature,
        String relativePath,
        FractionalCounts counts,
        ShareKind shareKind) {

    /** 明細の並び順：行き先・relativePath・シグネチャ（メソッド外の分が先）の順（BR8.7）。 */
    public static final Comparator<AllocationShare> ORDER = Comparator.comparing(AllocationShare::target)
            .thenComparing(AllocationShare::relativePath)
            .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder()));

    public AllocationShare {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(counts, "counts");
        if (target.isFeature() != (shareKind != null)) {
            throw new IllegalArgumentException("shareKind is required for a feature target and only for it");
        }
    }
}
