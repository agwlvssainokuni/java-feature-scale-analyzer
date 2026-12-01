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
package cherry.fsa.report;

import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.allocation.AllocationShare;
import cherry.fsa.allocation.FeatureTotals;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * E6 の各ファイルの1行を、列の順を明示して組み立てる（BR8.1、security-design.md 2）。jsonl・json・csv がこの同じ行から書くので、どの形式でも値は同じになる（FR5.2）。
 *
 * <p>値の型は、文字列（{@link String}）・分数（{@link Fraction}。{@code "分子/分母"} の文字列で書く）・表示の丸めた値（{@link BigDecimal}）・整数（{@link
 * Long}）・null のどれか。
 */
final class ReportRows {

    /** 表示の小数点以下の桁数（BR4.2）。 */
    static final int DISPLAY_SCALE = 2;

    /** features の列（E6）。 */
    static final List<String> FEATURE_COLUMNS = List.of(
            "runId",
            "rulesetVersion",
            "allocationMode",
            "featureId",
            "code",
            "comment",
            "blank",
            "codeDisplay",
            "commentDisplay",
            "blankDisplay",
            "directCode",
            "allocatedCode",
            "implicitCode",
            "reachedMethodCount");

    /** json・jsonl の features に足す comment・blank の内訳の列（BR5.1）。 */
    static final List<String> FEATURE_EXTRA_COLUMNS = List.of(
            "directComment", "directBlank", "allocatedComment", "allocatedBlank", "implicitComment", "implicitBlank");

    /** buckets の列（E6）。 */
    static final List<String> BUCKET_COLUMNS = List.of(
            "runId",
            "rulesetVersion",
            "allocationMode",
            "bucket",
            "code",
            "comment",
            "blank",
            "codeDisplay",
            "commentDisplay",
            "blankDisplay");

    /** shares の列（E6 の列に、どの行の分かの lineScope を互換のある追加として最後に足した）。 */
    static final List<String> SHARE_COLUMNS = List.of(
            "runId",
            "target",
            "featureId",
            "bucket",
            "signature",
            "relativePath",
            "shareKind",
            "matchedRuleId",
            "code",
            "comment",
            "blank",
            "lineScope");

    private ReportRows() {}

    /** 表示の値（小数第2位で HALF_UP。BR4.2）。 */
    static BigDecimal display(Fraction value) {
        return value.toBigDecimal(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 機能の行。
     *
     * @param model レポートの入力
     * @param totals 機能の合計
     * @param withExtras comment・blank の内訳を足すか（json・jsonl）
     * @return 列の順の行
     */
    static Map<String, Object> feature(ReportModel model, FeatureTotals totals, boolean withExtras) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("runId", model.runId());
        row.put("rulesetVersion", model.rulesetVersion());
        row.put("allocationMode", model.allocation().allocationMode().name());
        row.put("featureId", totals.featureId());
        counts(row, totals.total());
        row.put("directCode", totals.direct().code());
        row.put("allocatedCode", totals.allocated().code());
        row.put("implicitCode", totals.implicit().code());
        row.put("reachedMethodCount", (long) totals.reachedMethodCount());
        if (withExtras) {
            row.put("directComment", totals.direct().comment());
            row.put("directBlank", totals.direct().blank());
            row.put("allocatedComment", totals.allocated().comment());
            row.put("allocatedBlank", totals.allocated().blank());
            row.put("implicitComment", totals.implicit().comment());
            row.put("implicitBlank", totals.implicit().blank());
        }
        return row;
    }

    /**
     * 枠の行。
     *
     * @param model レポートの入力
     * @param bucket 枠
     * @param counts 枠の行数
     * @return 列の順の行
     */
    static Map<String, Object> bucket(ReportModel model, Bucket bucket, FractionalCounts counts) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("runId", model.runId());
        row.put("rulesetVersion", model.rulesetVersion());
        row.put("allocationMode", model.allocation().allocationMode().name());
        row.put("bucket", bucket.name());
        counts(row, counts);
        return row;
    }

    /**
     * 明細の行。
     *
     * @param model レポートの入力
     * @param share 明細
     * @return 列の順の行
     */
    static Map<String, Object> share(ReportModel model, AllocationShare share) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("runId", model.runId());
        row.put("target", share.target().kind().name());
        row.put("featureId", share.target().featureId());
        row.put(
                "bucket",
                share.target().isFeature()
                        ? null
                        : Objects.requireNonNull(share.target().bucket()).name());
        row.put(
                "signature",
                share.signature() == null ? null : share.signature().text());
        row.put("relativePath", share.relativePath());
        row.put(
                "shareKind",
                share.shareKind() == null ? null : share.shareKind().name());
        row.put("matchedRuleId", share.matchedRuleId());
        row.put("code", share.counts().code());
        row.put("comment", share.counts().comment());
        row.put("blank", share.counts().blank());
        row.put("lineScope", share.lineScope().name());
        return row;
    }

    private static void counts(Map<String, Object> row, FractionalCounts counts) {
        row.put("code", counts.code());
        row.put("comment", counts.comment());
        row.put("blank", counts.blank());
        row.put("codeDisplay", display(counts.code()));
        row.put("commentDisplay", display(counts.comment()));
        row.put("blankDisplay", display(counts.blank()));
    }

    /**
     * 枠の行数を、枠の宣言の順に返す。
     *
     * @param result 按分の結果
     * @return 枠と行数
     */
    static Map<Bucket, FractionalCounts> buckets(AllocationResult result) {
        Map<Bucket, FractionalCounts> buckets = new LinkedHashMap<>();
        for (Bucket bucket : Bucket.values()) {
            buckets.put(bucket, result.buckets().get(bucket));
        }
        return buckets;
    }
}
