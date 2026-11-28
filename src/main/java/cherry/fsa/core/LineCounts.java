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

/**
 * code / comment / blank の行数の組。
 *
 * @param code コードの行数
 * @param comment コメントの行数
 * @param blank 空行の行数
 */
public record LineCounts(long code, long comment, long blank) {

    /** すべて 0 の組。 */
    public static final LineCounts ZERO = new LineCounts(0, 0, 0);

    public LineCounts {
        if (code < 0 || comment < 0 || blank < 0) {
            throw new IllegalArgumentException(
                    "line counts must not be negative: code=" + code + ", comment=" + comment + ", blank=" + blank);
        }
    }

    /**
     * 1行の分類を1つ数えた組を返す。
     *
     * @param lineClass 行の分類
     * @return その分類だけが 1 の組
     */
    public static LineCounts of(LineClass lineClass) {
        return switch (lineClass) {
            case CODE -> new LineCounts(1, 0, 0);
            case COMMENT -> new LineCounts(0, 1, 0);
            case BLANK -> new LineCounts(0, 0, 1);
        };
    }

    /**
     * 足し算。
     *
     * @param other 足す組
     * @return 和
     */
    public LineCounts plus(LineCounts other) {
        return new LineCounts(code + other.code, comment + other.comment, blank + other.blank);
    }

    /**
     * 3つの和。
     *
     * @return code + comment + blank
     */
    public long total() {
        return code + comment + blank;
    }
}
