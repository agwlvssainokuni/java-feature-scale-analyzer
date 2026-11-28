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
import java.util.regex.Pattern;

/**
 * 対象ルートからの相対パス（{@code /} 区切り）に当てる glob（BR2.1・BR4.4、NFR4.2、security-design.md 5）。
 *
 * <p>除外の glob（scan）と、基盤コード定義の FILE / GLOB の当てはめ（u5 の allocation）の両方が使う。OS で振る舞いが変わる JDK の {@code
 * PathMatcher} は使わず、正規表現に変換する。大文字と小文字はどの OS でも区別する。
 *
 * <ul>
 *   <li>{@code **}：0 個以上のディレクトリ（区切りの間の1つの段として書く）
 *   <li>{@code *}：{@code /} を含まない 0 文字以上
 *   <li>{@code ?}：{@code /} 以外の1文字
 * </ul>
 *
 * <p>{@code [...]}・{@code {...}}、{@code \}、空の段（{@code a//b}・先頭や末尾の {@code /}）、段の一部としての {@code **} は誤り。
 */
public final class Glob {

    private final String pattern;
    private final Pattern regex;

    private Glob(String pattern, Pattern regex) {
        this.pattern = pattern;
        this.regex = regex;
    }

    /**
     * glob を読む。
     *
     * @param pattern glob
     * @return 読んだ glob
     * @throws IllegalArgumentException 書き方が誤っているとき（英語の内部の説明つき）
     */
    public static Glob compile(String pattern) {
        Objects.requireNonNull(pattern, "pattern");
        if (pattern.isEmpty()) {
            throw new IllegalArgumentException("empty pattern");
        }
        for (char c : new char[] {'[', ']', '{', '}', '\\'}) {
            if (pattern.indexOf(c) >= 0) {
                throw new IllegalArgumentException("unsupported character '" + c + "'");
            }
        }
        String[] segments = pattern.split("/", -1);
        StringBuilder re = new StringBuilder();
        boolean needSlash = false;
        for (int i = 0; i < segments.length; i++) {
            String segment = segments[i];
            boolean first = i == 0;
            boolean last = i == segments.length - 1;
            if (segment.isEmpty()) {
                throw new IllegalArgumentException("empty path segment");
            }
            if (segment.equals("**")) {
                if (last) {
                    re.append(first ? "[^/]+(?:/[^/]+)*" : "(?:/[^/]+)*");
                } else {
                    re.append(first ? "(?:[^/]+/)*" : "/(?:[^/]+/)*");
                }
                needSlash = false;
                continue;
            }
            if (segment.contains("**")) {
                throw new IllegalArgumentException("'**' must be a whole path segment");
            }
            if (needSlash) {
                re.append('/');
            }
            appendSegment(re, segment);
            needSlash = true;
        }
        return new Glob(pattern, Pattern.compile(re.toString()));
    }

    private static void appendSegment(StringBuilder re, String segment) {
        StringBuilder literal = new StringBuilder();
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == '*' || c == '?') {
                if (!literal.isEmpty()) {
                    re.append(Pattern.quote(literal.toString()));
                    literal.setLength(0);
                }
                re.append(c == '*' ? "[^/]*" : "[^/]");
            } else {
                literal.append(c);
            }
        }
        if (!literal.isEmpty()) {
            re.append(Pattern.quote(literal.toString()));
        }
    }

    /**
     * 相対パスが当てはまるか。
     *
     * <p>ディレクトリは、そのディレクトリの相対パス（末尾の {@code /} なし）で確かめる。{@code **}&#47;build&#47;{@code **} は {@code build} と
     * {@code a/build} にも当てはまる。
     *
     * @param relativePath 対象ルートからの相対パス（{@code /} 区切り）
     * @return 当てはまれば true
     */
    public boolean matches(String relativePath) {
        return regex.matcher(relativePath).matches();
    }

    /**
     * 書かれた glob。
     *
     * @return glob
     */
    public String pattern() {
        return pattern;
    }

    @Override
    public String toString() {
        return pattern;
    }
}
