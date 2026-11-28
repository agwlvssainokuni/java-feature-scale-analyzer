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

import org.junit.jupiter.api.Test;

class LineCountsTest {

    @Test
    void plusAndTotal() {
        LineCounts sum = new LineCounts(3, 2, 1).plus(new LineCounts(1, 1, 1));

        assertThat(sum).isEqualTo(new LineCounts(4, 3, 2));
        assertThat(sum.total()).isEqualTo(9);
    }

    @Test
    void ofLineClassCountsOne() {
        assertThat(LineCounts.of(LineClass.CODE)).isEqualTo(new LineCounts(1, 0, 0));
        assertThat(LineCounts.of(LineClass.COMMENT)).isEqualTo(new LineCounts(0, 1, 0));
        assertThat(LineCounts.of(LineClass.BLANK)).isEqualTo(new LineCounts(0, 0, 1));
    }

    @Test
    void rejectsNegative() {
        assertThatThrownBy(() -> new LineCounts(-1, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fractionalCountsFromLineCounts() {
        FractionalCounts counts = FractionalCounts.of(new LineCounts(10, 4, 2));

        assertThat(counts.total()).isEqualTo(Fraction.of(16));
        assertThat(counts.times(Fraction.of(1, 2))).isEqualTo(FractionalCounts.of(new LineCounts(5, 2, 1)));
        assertThat(counts.minus(counts).isZero()).isTrue();
    }

    @Test
    void allocationTargetOrderPutsFeaturesFirst() {
        assertThat(AllocationTarget.feature("B")).isLessThan(AllocationTarget.bucket(Bucket.PLATFORM));
        assertThat(AllocationTarget.feature("A")).isLessThan(AllocationTarget.feature("B"));
        assertThat(AllocationTarget.bucket(Bucket.UNREACHED)).isLessThan(AllocationTarget.bucket(Bucket.UNPARSED));
        assertThatThrownBy(() -> new AllocationTarget(AllocationTarget.Kind.FEATURE, null, Bucket.PLATFORM))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
