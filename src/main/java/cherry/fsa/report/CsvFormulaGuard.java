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

import org.jspecify.annotations.Nullable;

/**
 * csv を表計算ソフトで開いたときに、値が式として動くのを防ぐ（BR8.2、Q4、security-design.md 5）。
 *
 * <p>文字列の列の値が {@code =}・{@code +}・{@code -}・{@code @}・タブ・CR で始まるときだけ、先頭に {@code '} を付ける。数値・分数の列には使わない。付けたかどうかを覚え、md
 * の算出方法の節に書けるようにする。
 */
final class CsvFormulaGuard {

    private boolean guarded;

    /**
     * 文字列の列の値を守る。
     *
     * @param value 値（null は null のまま）
     * @return 必要なら先頭に {@code '} を付けた値
     */
    @Nullable
    String guard(@Nullable String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            guarded = true;
            return "'" + value;
        }
        return value;
    }

    /**
     * {@code '} を付けた値があったか。
     *
     * @return 1つでも付けていれば true
     */
    boolean guarded() {
        return guarded;
    }
}
