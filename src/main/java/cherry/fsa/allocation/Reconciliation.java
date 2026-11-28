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

import cherry.fsa.core.FractionalCounts;
import java.util.Objects;

/**
 * 総量の整合の結果（BR8.5）。diff = 全体総量 − 行き先の合計。3つとも 0 なら OK。
 *
 * @param status OK / NG
 * @param diff 差（丸める前の正確な値）
 */
public record Reconciliation(Status status, FractionalCounts diff) {

    /** 整合の判定。 */
    public enum Status {
        /** 一致した。 */
        OK,
        /** 一致しない。 */
        NG
    }

    public Reconciliation {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(diff, "diff");
        if ((status == Status.OK) != diff.isZero()) {
            throw new IllegalArgumentException("status must be OK exactly when diff is zero: " + status + " " + diff);
        }
    }

    /**
     * 差から判定を決める。
     *
     * @param diff 差
     * @return 整合の結果
     */
    public static Reconciliation of(FractionalCounts diff) {
        return new Reconciliation(diff.isZero() ? Status.OK : Status.NG, diff);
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
