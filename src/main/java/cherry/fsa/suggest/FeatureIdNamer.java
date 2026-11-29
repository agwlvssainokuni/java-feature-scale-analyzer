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
package cherry.fsa.suggest;

import cherry.fsa.core.MethodSignature;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 仮の機能 ID の付け方（BR2.1〜BR2.3、Q1・Q2）。
 *
 * <p>クラスの単純名とメソッド名を大文字の {@code _} 区切りにしてつなぐ（例：{@code OrderController#place} →
 * {@code ORDER_CONTROLLER_PLACE}）。同じ ID になるものには、シグネチャの辞書順で2つめから {@code _2}・{@code _3} …を付ける。
 */
final class FeatureIdNamer {

    /** 機能 ID の長さの上限（E2）。 */
    static final int MAX_LENGTH = 64;

    /** クラス名とメソッド名のどちらも英数字を含まないときの ID（E2 の featureId は1文字以上のため）。 */
    static final String FALLBACK = "FEATURE";

    private FeatureIdNamer() {}

    /**
     * 候補のシグネチャに仮の機能 ID を付ける。
     *
     * @param signatures 候補のシグネチャ（重複なし）
     * @return シグネチャから ID（シグネチャの辞書順。ID は候補の中で一意）
     */
    static Map<MethodSignature, String> assign(List<MethodSignature> signatures) {
        List<MethodSignature> sorted = new ArrayList<>(signatures);
        Collections.sort(sorted);
        Map<MethodSignature, String> bases = new LinkedHashMap<>();
        for (MethodSignature signature : sorted) {
            bases.put(signature, baseId(signature));
        }
        // BR2.3：付け足した ID が、ほかの候補のそのままの ID と重ならないよう、そのままの ID を先に押さえる
        Set<String> reserved = new HashSet<>(bases.values());
        Set<String> used = new HashSet<>();
        Map<String, Integer> nextNumber = new HashMap<>();
        Map<MethodSignature, String> ids = new LinkedHashMap<>();
        for (Map.Entry<MethodSignature, String> entry : bases.entrySet()) {
            String base = entry.getValue();
            String id;
            if (used.add(base)) {
                id = base;
            } else {
                int number = nextNumber.getOrDefault(base, 2);
                do {
                    id = withSuffix(base, number);
                    number++;
                } while (reserved.contains(id) || used.contains(id));
                nextNumber.put(base, number);
                used.add(id);
            }
            ids.put(entry.getKey(), id);
        }
        return Collections.unmodifiableMap(ids);
    }

    /** BR2.2：番号を付ける前の ID（64 文字まで）。 */
    static String baseId(MethodSignature signature) {
        String type = signature.declaringType();
        int cut = Math.max(type.lastIndexOf('.'), type.lastIndexOf('$'));
        String simpleName = type.substring(cut + 1);
        String id = normalize(words(simpleName) + "_" + words(signature.name()));
        if (id.isEmpty()) {
            id = FALLBACK;
        }
        return truncate(id, MAX_LENGTH);
    }

    /** 番号の付け足しの分を残して切り、{@code _<番号>} を付ける。 */
    private static String withSuffix(String base, int number) {
        String suffix = "_" + number;
        return truncate(base, MAX_LENGTH - suffix.length()) + suffix;
    }

    /** 単語の区切りに {@code _} を入れる：小文字か数字の後の大文字、大文字の並びの最後の大文字の後に小文字が続くところ。 */
    private static String words(String name) {
        StringBuilder sb = new StringBuilder(name.length() + 8);
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (i > 0 && isAsciiUpper(c)) {
                char previous = name.charAt(i - 1);
                boolean afterLowerOrDigit = isAsciiLower(previous) || isAsciiDigit(previous);
                boolean endOfUpperRun =
                        isAsciiUpper(previous) && i + 1 < name.length() && isAsciiLower(name.charAt(i + 1));
                if (afterLowerOrDigit || endOfUpperRun) {
                    sb.append('_');
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** 英数字以外を {@code _} にし、続く {@code _} を1つにまとめ、前後の {@code _} を除いて大文字にする（{@code <init>} は INIT になる）。 */
    private static String normalize(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean alphanumeric = isAsciiUpper(c) || isAsciiLower(c) || isAsciiDigit(c);
            char next = alphanumeric ? c : '_';
            if (next == '_' && (sb.isEmpty() || sb.charAt(sb.length() - 1) == '_')) {
                continue;
            }
            sb.append(next);
        }
        return trimUnderscores(sb.toString()).toUpperCase(Locale.ROOT);
    }

    private static String truncate(String id, int length) {
        if (id.length() <= length) {
            return id;
        }
        String cut = trimUnderscores(id.substring(0, length));
        return cut.isEmpty() ? FALLBACK : cut;
    }

    private static String trimUnderscores(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == '_') {
            start++;
        }
        while (end > start && text.charAt(end - 1) == '_') {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isAsciiUpper(char c) {
        return c >= 'A' && c <= 'Z';
    }

    private static boolean isAsciiLower(char c) {
        return c >= 'a' && c <= 'z';
    }

    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
