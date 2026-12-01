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

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 診断と誤りの文に入れる値の加工（NFR10.7、security-design.md 6）。
 *
 * <p>信頼できない入力（定義ファイル・設定ファイル・ビルド定義・ソース）から来た値を {@link Diagnostic#message()} と {@link InputProblem} の
 * reason・fix・item に入れるときは、必ずこれを通す。ターミナルを壊さないよう、値の中の制御文字などを見える形にし、長い値を切る。
 */
public final class DisplayText {

    /** 値を切る長さ（コードポイントの数）。 */
    public static final int MAX_CODE_POINTS = 200;

    /** 切ったことを示す印。 */
    static final String ELLIPSIS = "…";

    private DisplayText() {}

    /**
     * 値を表示できる形にする。
     *
     * <p>コードポイントで数えて {@value #MAX_CODE_POINTS} 文字を超えれば切って「…」を付ける。制御文字（U+0000〜U+001F・U+007F〜U+009F。改行とタブを含む）、行と段落の区切り（U+2028・U+2029）、双方向の文字の制御（U+061C・U+200E・U+200F・U+202A〜U+202E・U+2066〜U+2069）は
     * 「バックスラッシュ・u・16 進の 4 桁」の形にする（例：ESC は 5 文字の {@code \u001B}）。
     *
     * @param value 値（null は空の文字列にする）
     * @return 加工した値
     */
    public static String quote(@Nullable String value) {
        if (value == null) {
            return "";
        }
        int length = value.codePointCount(0, value.length());
        String head =
                length > MAX_CODE_POINTS ? value.substring(0, value.offsetByCodePoints(0, MAX_CODE_POINTS)) : value;
        StringBuilder sb = new StringBuilder(head.length() + 8);
        head.codePoints().forEach(cp -> {
            if (needsEscape(cp)) {
                sb.append(String.format(Locale.ROOT, "\\u%04X", cp));
            } else {
                sb.appendCodePoint(cp);
            }
        });
        if (length > MAX_CODE_POINTS) {
            sb.append(ELLIPSIS);
        }
        return sb.toString();
    }

    private static boolean needsEscape(int cp) {
        return cp <= 0x1F
                || (cp >= 0x7F && cp <= 0x9F)
                || cp == 0x2028
                || cp == 0x2029
                || cp == 0x061C
                || cp == 0x200E
                || cp == 0x200F
                || (cp >= 0x202A && cp <= 0x202E)
                || (cp >= 0x2066 && cp <= 0x2069);
    }
}
