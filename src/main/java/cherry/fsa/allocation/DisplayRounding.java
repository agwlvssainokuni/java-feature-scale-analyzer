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

import cherry.fsa.allocation.Reconciliation.DisplayRoundingNote;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * 表示の丸めと、丸めによる表示上の差の注記の値（BR4.2）。
 *
 * <p>小数第2位で HALF_UP に丸める（0.005 は 0.01）。整合の判定には使わない（判定は正確な分数で行う）。出力の部品（report）も同じ丸め（小数第2位・HALF_UP）を使う。
 */
final class DisplayRounding {

    /** 表示の小数点以下の桁数。 */
    static final int SCALE = 2;

    private DisplayRounding() {}

    /**
     * 表示の値に丸める。
     *
     * @param value 正確な値
     * @return 小数第2位で HALF_UP に丸めた値
     */
    static BigDecimal round(Fraction value) {
        return value.toBigDecimal(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 表示の文字列にする（指数の表記にしない）。
     *
     * @param value 正確な値
     * @return 例：{@code "3.33"}
     */
    static String display(Fraction value) {
        return round(value).toPlainString();
    }

    /**
     * 行の種類の値を取り出す。
     *
     * @param counts 行数の組
     * @param lineClass 行の種類
     * @return その行の種類の値
     */
    static Fraction of(FractionalCounts counts, LineClass lineClass) {
        return switch (lineClass) {
            case CODE -> counts.code();
            case COMMENT -> counts.comment();
            case BLANK -> counts.blank();
        };
    }

    /**
     * 表示上の合計（各行き先の丸めた値の和）が全体総量と合わない行の種類ごとに、注記の値を作る。
     *
     * @param targets 行き先ごとの合計（すべての機能と4つの枠）
     * @param grandTotals 全体総量
     * @return 注記の値（code・comment・blank の順。差のない行の種類は入れない）
     */
    static List<DisplayRoundingNote> notes(Collection<FractionalCounts> targets, LineCounts grandTotals) {
        List<DisplayRoundingNote> notes = new ArrayList<>();
        for (LineClass lineClass : LineClass.values()) {
            BigDecimal shown = BigDecimal.ZERO.setScale(SCALE);
            for (FractionalCounts counts : targets) {
                shown = shown.add(round(of(counts, lineClass)));
            }
            long total = switch (lineClass) {
                case CODE -> grandTotals.code();
                case COMMENT -> grandTotals.comment();
                case BLANK -> grandTotals.blank();
            };
            BigDecimal diff = BigDecimal.valueOf(total).setScale(SCALE).subtract(shown);
            if (diff.signum() != 0) {
                notes.add(new DisplayRoundingNote(lineClass, shown, total, diff));
            }
        }
        return notes;
    }
}
