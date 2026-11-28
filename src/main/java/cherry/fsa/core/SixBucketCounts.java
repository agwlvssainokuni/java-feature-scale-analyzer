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
 * メソッド内とメソッド外の行数の組（FR2.3 の6区分）。
 *
 * @param inMethod メソッド内の行数
 * @param outsideMethod メソッド外の行数
 */
public record SixBucketCounts(LineCounts inMethod, LineCounts outsideMethod) {

    public SixBucketCounts {
        Objects.requireNonNull(inMethod, "inMethod");
        Objects.requireNonNull(outsideMethod, "outsideMethod");
    }
}
