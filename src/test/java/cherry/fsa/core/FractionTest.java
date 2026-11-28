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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import org.junit.jupiter.api.Test;

class FractionTest {

    @Test
    void isReducedOnCreation() {
        Fraction fraction = Fraction.of(6, 4);

        assertThat(fraction.numerator()).isEqualTo(BigInteger.valueOf(3));
        assertThat(fraction.denominator()).isEqualTo(BigInteger.valueOf(2));
        assertThat(fraction).isEqualTo(Fraction.of(3, 2));
    }

    @Test
    void denominatorIsAlwaysPositive() {
        assertThat(Fraction.of(1, -3)).isEqualTo(Fraction.of(-1, 3));
        assertThat(Fraction.of(-2, -4)).isEqualTo(Fraction.of(1, 2));
        assertThat(Fraction.of(0, -5)).isEqualTo(Fraction.ZERO);
    }

    @Test
    void threeThirdsOfTenSumToTen() {
        Fraction third = Fraction.of(10).dividedBy(Fraction.of(3));

        assertThat(third).hasToString("10/3");
        assertThat(third.plus(third).plus(third)).isEqualTo(Fraction.of(10)).hasToString("10");
    }

    @Test
    void arithmeticAndComparison() {
        Fraction a = Fraction.of(1, 2);
        Fraction b = Fraction.of(1, 3);

        assertThat(a.plus(b)).isEqualTo(Fraction.of(5, 6));
        assertThat(a.minus(b)).isEqualTo(Fraction.of(1, 6));
        assertThat(a.times(b)).isEqualTo(Fraction.of(1, 6));
        assertThat(a.dividedBy(b)).isEqualTo(Fraction.of(3, 2));
        assertThat(a).isGreaterThan(b);
        assertThat(b.minus(b).isZero()).isTrue();
    }

    @Test
    void doesNotOverflow() {
        Fraction big = new Fraction(BigInteger.valueOf(Long.MAX_VALUE), BigInteger.ONE);

        assertThat(big.times(big).toString())
                .isEqualTo(BigInteger.valueOf(Long.MAX_VALUE).pow(2).toString());
    }

    @Test
    void zeroDenominatorIsInternalError() {
        assertThatThrownBy(() -> Fraction.of(1, 0)).isInstanceOf(FsaInternalException.class);
        assertThatThrownBy(() -> Fraction.ONE.dividedBy(Fraction.ZERO)).isInstanceOf(FsaInternalException.class);
    }

    @Test
    void roundsForDisplayOnly() {
        assertThat(Fraction.of(10, 3).toBigDecimal(2, RoundingMode.HALF_UP)).isEqualTo(new BigDecimal("3.33"));
        assertThat(Fraction.of(5, 8).toBigDecimal(2, RoundingMode.HALF_UP)).isEqualTo(new BigDecimal("0.63"));
    }
}
