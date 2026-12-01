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
package cherry.fsa.messages;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 言語を選んで文言を返す既定の実装（BR10.1）。
 *
 * <p>英語の文言が万一欠けている鍵は日本語に戻し、その鍵を一度だけ覚える（{@link #fallbackKeys()}）。Cli がそれを MESSAGE_FALLBACK の診断にする（この部品は CoreModel
 * に依存しないため、診断そのものは作らない）。数値の引数は桁区切りを付けずにそのまま埋める。
 */
final class DefaultMessages implements Messages {

    private final Map<MessageKey, String> japanese;
    private final Map<MessageKey, String> english;
    private final Set<MessageKey> fallbacks = new LinkedHashSet<>();

    DefaultMessages(Map<MessageKey, String> japanese, Map<MessageKey, String> english) {
        this.japanese = copy(Objects.requireNonNull(japanese, "japanese"));
        this.english = copy(Objects.requireNonNull(english, "english"));
    }

    private static Map<MessageKey, String> copy(Map<MessageKey, String> texts) {
        Map<MessageKey, String> copy = new EnumMap<>(MessageKey.class);
        copy.putAll(texts);
        return copy;
    }

    @Override
    public String text(MessageKey key, Language language, @Nullable Object... args) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(language, "language");
        String pattern = language == Language.EN ? english.get(key) : japanese.get(key);
        Language used = language;
        if (pattern == null && language == Language.EN) {
            pattern = japanese.get(key);
            used = Language.JA;
            synchronized (fallbacks) {
                fallbacks.add(key);
            }
        }
        if (pattern == null) {
            throw new IllegalStateException("no message for key " + key);
        }
        return format(pattern, used, args);
    }

    @Override
    public List<MessageKey> fallbackKeys() {
        synchronized (fallbacks) {
            return List.copyOf(new ArrayList<>(fallbacks));
        }
    }

    /**
     * 文言の形に引数を埋める（数値は桁区切りを付けない）。
     *
     * @param pattern {@link MessageFormat} の形の文言
     * @param language 言語
     * @param args 埋める値
     * @return 文言
     */
    static String format(String pattern, Language language, @Nullable Object... args) {
        Object[] values = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            values[i] = args[i] instanceof Number || args[i] == null ? String.valueOf(args[i]) : args[i];
        }
        Locale locale = language == Language.JA ? Locale.JAPANESE : Locale.ENGLISH;
        return new MessageFormat(pattern, locale).format(values);
    }
}
