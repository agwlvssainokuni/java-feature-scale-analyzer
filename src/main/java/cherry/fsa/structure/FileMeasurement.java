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
package cherry.fsa.structure;

import cherry.fsa.core.LineCounts;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.SixBucketCounts;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * ファイルごとの計測（持ち主：StructureAnalyzer。BR4.4）。
 *
 * @param relativePath 対象ルートからの相対パス
 * @param sixBucketCounts メソッド内（全メソッドの和）とメソッド外
 * @param unattributed 未帰属
 * @param parseStatus 構文の解析の結果
 * @param parseFailureReason 解析できなかった理由（UNPARSED のときだけ。ほかは null）
 */
public record FileMeasurement(
        String relativePath,
        SixBucketCounts sixBucketCounts,
        LineCounts unattributed,
        ParseStatus parseStatus,
        @Nullable String parseFailureReason) {

    public FileMeasurement {
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(sixBucketCounts, "sixBucketCounts");
        Objects.requireNonNull(unattributed, "unattributed");
        Objects.requireNonNull(parseStatus, "parseStatus");
        if ((parseStatus == ParseStatus.UNPARSED) != (parseFailureReason != null)) {
            throw new IllegalArgumentException("parseFailureReason is required exactly when UNPARSED");
        }
    }
}
