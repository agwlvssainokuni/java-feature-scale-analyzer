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

import cherry.fsa.core.DisplayText;
import org.jspecify.annotations.Nullable;

/**
 * md に書く値の加工（BR8.3、NFR10.12、security-design.md 5）。
 *
 * <p>パス・シグネチャ・説明などの値は、まず {@link DisplayText#quote(String)} で制御文字を見える形にして長い値を切り、Markdown の表を壊さないよう {@code |} を {@code \|}
 * に、改行を空白にする。
 */
final class MarkdownText {

    private MarkdownText() {}

    /**
     * 表のセルや本文に入れる値にする。
     *
     * @param value 値（null は空の文字列）
     * @return 加工した値
     */
    static String cell(@Nullable String value) {
        String quoted = DisplayText.quote(value);
        StringBuilder sb = new StringBuilder(quoted.length() + 4);
        for (int i = 0; i < quoted.length(); i++) {
            char c = quoted.charAt(i);
            switch (c) {
                case '|' -> sb.append("\\|");
                case '\n', '\r' -> sb.append(' ');
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
