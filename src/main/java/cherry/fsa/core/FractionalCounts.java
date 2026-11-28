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

import java.util.Objects;

/**
 * code / comment / blank の分数の組。
 *
 * @param code コードの行数
 * @param comment コメントの行数
 * @param blank 空行の行数
 */
public record FractionalCounts(Fraction code, Fraction comment, Fraction blank) {

    /** すべて 0 の組。 */
    public static final FractionalCounts ZERO = new FractionalCounts(Fraction.ZERO, Fraction.ZERO, Fraction.ZERO);

    public FractionalCounts {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(comment, "comment");
        Objects.requireNonNull(blank, "blank");
    }

    /**
     * 整数の行数の組から作る。
     *
     * @param counts 行数の組
     * @return 同じ値の分数の組
     */
    public static FractionalCounts of(LineCounts counts) {
        return new FractionalCounts(
                Fraction.of(counts.code()), Fraction.of(counts.comment()), Fraction.of(counts.blank()));
    }

    /**
     * 足し算。
     *
     * @param other 足す組
     * @return 和
     */
    public FractionalCounts plus(FractionalCounts other) {
        return new FractionalCounts(code.plus(other.code), comment.plus(other.comment), blank.plus(other.blank));
    }

    /**
     * 引き算。
     *
     * @param other 引く組
     * @return 差
     */
    public FractionalCounts minus(FractionalCounts other) {
        return new FractionalCounts(code.minus(other.code), comment.minus(other.comment), blank.minus(other.blank));
    }

    /**
     * 3つとも同じ数を掛ける。
     *
     * @param factor 掛ける数
     * @return 積
     */
    public FractionalCounts times(Fraction factor) {
        return new FractionalCounts(code.times(factor), comment.times(factor), blank.times(factor));
    }

    /**
     * 3つの和。
     *
     * @return code + comment + blank
     */
    public Fraction total() {
        return code.plus(comment).plus(blank);
    }

    /**
     * 3つとも 0 かどうか。
     *
     * @return すべて 0 なら true
     */
    public boolean isZero() {
        return code.isZero() && comment.isZero() && blank.isZero();
    }
}
