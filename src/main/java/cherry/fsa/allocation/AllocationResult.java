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

import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 按分の結果（C5）。ほかの部品のエンティティを参照せず、featureId・シグネチャ・パスを値として持つ。
 *
 * @param runId 実行 ID
 * @param allocationMode 按分方式
 * @param shares 按分の明細（{@link AllocationShare#ORDER} の順）
 * @param perFeature 機能ごとの規模（featureId の辞書順。到達が 0 の機能も 0 で持つ）
 * @param buckets 枠ごとの行数（4つの枠をすべて持つ）
 * @param grandTotals 全体総量
 * @param reconciliation 総量の整合
 * @param equalSplitFallbacks CALL_COUNT の重みの合計が 0 で均等割りに切り替えたメソッド（シグネチャの辞書順）
 * @param diagnostics 按分の段階の診断（EQUAL_SPLIT_FALLBACK）
 * @param platformByRule 基盤コードの規則ごとの行数（規則の id の辞書順。当てはまらなかった規則も 0 で持つ。u5 で追加）
 */
public record AllocationResult(
        String runId,
        AllocationMode allocationMode,
        List<AllocationShare> shares,
        Map<String, FeatureTotals> perFeature,
        Map<Bucket, FractionalCounts> buckets,
        LineCounts grandTotals,
        Reconciliation reconciliation,
        List<MethodSignature> equalSplitFallbacks,
        List<Diagnostic> diagnostics,
        Map<String, FractionalCounts> platformByRule) {

    public AllocationResult {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(allocationMode, "allocationMode");
        shares = List.copyOf(shares);
        perFeature = Collections.unmodifiableMap(new TreeMap<>(perFeature));
        EnumMap<Bucket, FractionalCounts> bucketCopy = new EnumMap<>(Bucket.class);
        bucketCopy.putAll(buckets);
        for (Bucket bucket : Bucket.values()) {
            if (!bucketCopy.containsKey(bucket)) {
                throw new IllegalArgumentException("buckets must contain every bucket: missing " + bucket);
            }
        }
        buckets = Collections.unmodifiableMap(bucketCopy);
        Objects.requireNonNull(grandTotals, "grandTotals");
        Objects.requireNonNull(reconciliation, "reconciliation");
        equalSplitFallbacks = List.copyOf(equalSplitFallbacks);
        diagnostics = List.copyOf(diagnostics);
        platformByRule = Collections.unmodifiableMap(new TreeMap<>(platformByRule));
    }

    /**
     * u1 との互換の形で作る（規則ごとの行数は空）。テストの細工などに使う。
     *
     * @param runId 実行 ID
     * @param allocationMode 按分方式
     * @param shares 按分の明細
     * @param perFeature 機能ごとの規模
     * @param buckets 枠ごとの行数
     * @param grandTotals 全体総量
     * @param reconciliation 総量の整合
     * @param equalSplitFallbacks 均等割りに切り替えたメソッド
     * @param diagnostics 按分の段階の診断
     */
    public AllocationResult(
            String runId,
            AllocationMode allocationMode,
            List<AllocationShare> shares,
            Map<String, FeatureTotals> perFeature,
            Map<Bucket, FractionalCounts> buckets,
            LineCounts grandTotals,
            Reconciliation reconciliation,
            List<MethodSignature> equalSplitFallbacks,
            List<Diagnostic> diagnostics) {
        this(
                runId,
                allocationMode,
                shares,
                perFeature,
                buckets,
                grandTotals,
                reconciliation,
                equalSplitFallbacks,
                diagnostics,
                Map.of());
    }

    /**
     * 行き先の合計（各機能の合計 ＋ 4つの枠）。全体総量 − 差 と等しい。
     *
     * @return 行き先の合計
     */
    public FractionalCounts sumOfTargets() {
        return FractionalCounts.of(grandTotals).minus(reconciliation.diff());
    }
}
