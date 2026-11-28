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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * 正確な分数（FR4.6、BR1.2）。
 *
 * <p>作るたびに既約にし、分母を正にする。分母 0 は作らない（{@link FsaInternalException}）。桁数の上限はない。
 *
 * @param numerator 分子
 * @param denominator 分母（正）
 */
public record Fraction(BigInteger numerator, BigInteger denominator) implements Comparable<Fraction> {

    /** 0。 */
    public static final Fraction ZERO = new Fraction(BigInteger.ZERO, BigInteger.ONE);

    /** 1。 */
    public static final Fraction ONE = new Fraction(BigInteger.ONE, BigInteger.ONE);

    public Fraction {
        Objects.requireNonNull(numerator, "numerator");
        Objects.requireNonNull(denominator, "denominator");
        if (denominator.signum() == 0) {
            throw new FsaInternalException("fraction denominator must not be zero (numerator=" + numerator + ")");
        }
        if (denominator.signum() < 0) {
            numerator = numerator.negate();
            denominator = denominator.negate();
        }
        BigInteger gcd = numerator.gcd(denominator);
        if (!gcd.equals(BigInteger.ONE)) {
            numerator = numerator.divide(gcd);
            denominator = denominator.divide(gcd);
        }
    }

    /**
     * 整数の分数。
     *
     * @param value 整数
     * @return 分母 1 の分数
     */
    public static Fraction of(long value) {
        return new Fraction(BigInteger.valueOf(value), BigInteger.ONE);
    }

    /**
     * 分子と分母から作る。
     *
     * @param numerator 分子
     * @param denominator 分母（0 は不可）
     * @return 既約の分数
     */
    public static Fraction of(long numerator, long denominator) {
        return new Fraction(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
    }

    /**
     * 足し算。
     *
     * @param other 足す数
     * @return 和
     */
    public Fraction plus(Fraction other) {
        return new Fraction(
                numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
                denominator.multiply(other.denominator));
    }

    /**
     * 引き算。
     *
     * @param other 引く数
     * @return 差
     */
    public Fraction minus(Fraction other) {
        return plus(other.negate());
    }

    /**
     * 掛け算。
     *
     * @param other 掛ける数
     * @return 積
     */
    public Fraction times(Fraction other) {
        return new Fraction(numerator.multiply(other.numerator), denominator.multiply(other.denominator));
    }

    /**
     * 割り算。
     *
     * @param other 割る数（0 は内部エラー）
     * @return 商
     */
    public Fraction dividedBy(Fraction other) {
        return new Fraction(numerator.multiply(other.denominator), denominator.multiply(other.numerator));
    }

    /**
     * 符号を反転する。
     *
     * @return 符号を反転した数
     */
    public Fraction negate() {
        return new Fraction(numerator.negate(), denominator);
    }

    /**
     * 0 かどうか。
     *
     * @return 0 なら true
     */
    public boolean isZero() {
        return numerator.signum() == 0;
    }

    /**
     * 小数にする（表示のため。整合の判定には使わない）。
     *
     * @param scale 小数点以下の桁数
     * @param roundingMode 丸め方
     * @return 丸めた小数
     */
    public BigDecimal toBigDecimal(int scale, RoundingMode roundingMode) {
        return new BigDecimal(numerator).divide(new BigDecimal(denominator), scale, roundingMode);
    }

    @Override
    public int compareTo(Fraction other) {
        return numerator.multiply(other.denominator).compareTo(other.numerator.multiply(denominator));
    }

    /**
     * {@code "10/3"} の形の文字列。整数は {@code "5"}。
     *
     * @return 分数の文字列
     */
    @Override
    public String toString() {
        return denominator.equals(BigInteger.ONE) ? numerator.toString() : numerator + "/" + denominator;
    }
}
