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
import cherry.fsa.core.LineClass;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 総量の整合の結果（BR4.1・BR4.2）。diff = 全体総量 − 行き先の合計。3つとも 0 なら OK。
 *
 * @param status OK / NG
 * @param diff 差（丸める前の正確な値）
 * @param sumOfTargets 行き先ごとの合計（すべての機能と4つの枠。行き先の順。u5 で追加）
 * @param displayRoundingNotes 丸めで表示上の合計が全体総量と合わない行の種類ごとの注記の値（code・comment・blank の順。u5 で追加）
 */
public record Reconciliation(
        Status status,
        FractionalCounts diff,
        Map<AllocationTarget, FractionalCounts> sumOfTargets,
        List<DisplayRoundingNote> displayRoundingNotes) {

    /** 整合の判定。 */
    public enum Status {
        /** 一致した。 */
        OK,
        /** 一致しない。 */
        NG
    }

    /**
     * 表示の丸めの注記の値（言語によらない。md の文は Messages で作る。BR4.2）。
     *
     * @param lineClass 行の種類
     * @param displayedSum 表示上の合計（丸めた値を足したもの）
     * @param total 全体総量
     * @param diff 全体総量 − 表示上の合計
     */
    public record DisplayRoundingNote(LineClass lineClass, BigDecimal displayedSum, long total, BigDecimal diff) {
        public DisplayRoundingNote {
            Objects.requireNonNull(lineClass, "lineClass");
            Objects.requireNonNull(displayedSum, "displayedSum");
            Objects.requireNonNull(diff, "diff");
        }
    }

    public Reconciliation {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(diff, "diff");
        if ((status == Status.OK) != diff.isZero()) {
            throw new IllegalArgumentException("status must be OK exactly when diff is zero: " + status + " " + diff);
        }
        sumOfTargets = Collections.unmodifiableMap(new TreeMap<>(sumOfTargets));
        displayRoundingNotes = List.copyOf(displayRoundingNotes);
    }

    /**
     * 差だけから判定を決める（u1 との互換。行き先ごとの合計と注記は空）。
     *
     * @param diff 差
     * @return 整合の結果
     */
    public static Reconciliation of(FractionalCounts diff) {
        return of(diff, Map.of(), List.of());
    }

    /**
     * 差から判定を決める。
     *
     * @param diff 差
     * @param sumOfTargets 行き先ごとの合計
     * @param displayRoundingNotes 表示の丸めの注記の値
     * @return 整合の結果
     */
    public static Reconciliation of(
            FractionalCounts diff,
            Map<AllocationTarget, FractionalCounts> sumOfTargets,
            List<DisplayRoundingNote> displayRoundingNotes) {
        return new Reconciliation(diff.isZero() ? Status.OK : Status.NG, diff, sumOfTargets, displayRoundingNotes);
    }

    /**
     * 整合が OK かどうか。
     *
     * @return OK なら true
     */
    public boolean isOk() {
        return status == Status.OK;
    }
}
