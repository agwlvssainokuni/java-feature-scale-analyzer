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

/**
 * 構文解析の前に、本文の括弧（丸括弧・波括弧・角括弧）の入れ子の深さを数える（code-generation-plan.md Step 4）。
 *
 * <p>コメント・文字列・文字リテラル・テキストブロックの中の括弧は数えない。閉じ括弧が多すぎても 0 より下にはしない。
 */
final class NestingDepth {

    private NestingDepth() {}

    /**
     * 括弧の入れ子の最も深い段数。
     *
     * @param text 本文
     * @return 段数（括弧がなければ 0）
     */
    static int maxDepth(String text) {
        int depth = 0;
        int max = 0;
        int i = 0;
        int length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            char next = i + 1 < length ? text.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                i = skipLine(text, i);
            } else if (c == '/' && next == '*') {
                int end = text.indexOf("*/", i + 2);
                i = end < 0 ? length : end + 2;
            } else if (c == '"' && text.startsWith("\"\"\"", i)) {
                i = skipTextBlock(text, i + 3);
            } else if (c == '"' || c == '\'') {
                i = skipQuoted(text, i + 1, c);
            } else {
                if (c == '(' || c == '{' || c == '[') {
                    depth++;
                    max = Math.max(max, depth);
                } else if ((c == ')' || c == '}' || c == ']') && depth > 0) {
                    depth--;
                }
                i++;
            }
        }
        return max;
    }

    private static int skipLine(String text, int from) {
        int i = from;
        while (i < text.length() && text.charAt(i) != '\n' && text.charAt(i) != '\r') {
            i++;
        }
        return i;
    }

    /** 文字列・文字リテラルの終わりの次の位置。行末で閉じていなければ行末まで。 */
    private static int skipQuoted(String text, int from, char quote) {
        int i = from;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
            } else if (c == quote) {
                return i + 1;
            } else if (c == '\n' || c == '\r') {
                return i;
            } else {
                i++;
            }
        }
        return text.length();
    }

    /** テキストブロックの終わり（{@code \} で始まらない {@code """}）の次の位置。 */
    private static int skipTextBlock(String text, int from) {
        int i = from;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
            } else if (text.startsWith("\"\"\"", i)) {
                return i + 3;
            } else {
                i++;
            }
        }
        return text.length();
    }
}
