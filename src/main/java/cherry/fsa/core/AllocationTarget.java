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
package cherry.fsa.core;

import java.util.Comparator;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 行の行き先。機能か、機能以外の枠のどちらか1つ（C1）。
 *
 * <p>並び順は、機能（featureId の辞書順）が先、枠（{@link Bucket} の宣言の順）が後（BR8.7）。
 *
 * @param kind 行き先の種類
 * @param featureId 機能の ID（kind が FEATURE のとき。ほかは null）
 * @param bucket 枠（kind が BUCKET のとき。ほかは null）
 */
public record AllocationTarget(
        Kind kind, @Nullable String featureId, @Nullable Bucket bucket) implements Comparable<AllocationTarget> {

    /** 行き先の種類。 */
    public enum Kind {
        /** 機能。 */
        FEATURE,
        /** 機能以外の枠。 */
        BUCKET
    }

    private static final Comparator<AllocationTarget> ORDER = Comparator.comparing(AllocationTarget::kind)
            .thenComparing(AllocationTarget::featureId, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(AllocationTarget::bucket, Comparator.nullsFirst(Comparator.naturalOrder()));

    public AllocationTarget {
        Objects.requireNonNull(kind, "kind");
        switch (kind) {
            case FEATURE -> {
                if (featureId == null || featureId.isEmpty() || bucket != null) {
                    throw new IllegalArgumentException("a FEATURE target needs featureId only");
                }
            }
            case BUCKET -> {
                if (bucket == null || featureId != null) {
                    throw new IllegalArgumentException("a BUCKET target needs bucket only");
                }
            }
        }
    }

    /**
     * 機能の行き先。
     *
     * @param featureId 機能の ID
     * @return 行き先
     */
    public static AllocationTarget feature(String featureId) {
        return new AllocationTarget(Kind.FEATURE, featureId, null);
    }

    /**
     * 枠の行き先。
     *
     * @param bucket 枠
     * @return 行き先
     */
    public static AllocationTarget bucket(Bucket bucket) {
        return new AllocationTarget(Kind.BUCKET, null, bucket);
    }

    /**
     * 機能の行き先かどうか。
     *
     * @return 機能なら true
     */
    public boolean isFeature() {
        return kind == Kind.FEATURE;
    }

    @Override
    public int compareTo(AllocationTarget other) {
        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {
        return isFeature() ? "FEATURE:" + featureId : "BUCKET:" + bucket;
    }
}
