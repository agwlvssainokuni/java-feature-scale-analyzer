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

import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;

/**
 * 1つの行き先の code・comment・blank を、分母ごとにまとめて足す入れ物（NFR1.5、security-design.md 1）。
 *
 * <p>足すときは、その分母の分子の合計に整数で足すだけ（約分も通分もしない）。合計を取り出すときだけ、分母の最小公倍数で一度に通分して約分する。分母の種類が多くても（CALL_COUNT で重みの合計がメソッドごとに違うとき）、取り出しの計算は分母の種類の数に比例する。
 */
final class FractionAccumulator {

    private final Map<BigInteger, BigInteger> code = new HashMap<>();
    private final Map<BigInteger, BigInteger> comment = new HashMap<>();
    private final Map<BigInteger, BigInteger> blank = new HashMap<>();

    /**
     * 足す。
     *
     * @param counts 足す行数
     */
    void add(FractionalCounts counts) {
        add(code, counts.code());
        add(comment, counts.comment());
        add(blank, counts.blank());
    }

    private static void add(Map<BigInteger, BigInteger> sums, Fraction value) {
        if (!value.isZero()) {
            sums.merge(value.denominator(), value.numerator(), BigInteger::add);
        }
    }

    /**
     * 合計を取り出す。
     *
     * @return 足したものの合計（既約の分数）
     */
    FractionalCounts total() {
        return new FractionalCounts(total(code), total(comment), total(blank));
    }

    private static Fraction total(Map<BigInteger, BigInteger> sums) {
        if (sums.isEmpty()) {
            return Fraction.ZERO;
        }
        // 分母の最小公倍数に通分して一度に足す（HashMap の順は結果に影響しない：整数の和は順によらない）
        BigInteger lcm = BigInteger.ONE;
        for (BigInteger denominator : sums.keySet()) {
            lcm = lcm.divide(lcm.gcd(denominator)).multiply(denominator);
        }
        BigInteger numerator = BigInteger.ZERO;
        for (Map.Entry<BigInteger, BigInteger> entry : sums.entrySet()) {
            numerator = numerator.add(entry.getValue().multiply(lcm.divide(entry.getKey())));
        }
        return new Fraction(numerator, lcm);
    }
}
