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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** 日本語と英語の文言、言語の選び方、欠けたときの戻し方（BR10.1）。 */
class DefaultMessagesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    private final Messages messages = Messages.create();

    private static Set<String> placeholders(String pattern) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = PLACEHOLDER.matcher(pattern);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    void everyKeyHasJapaneseAndEnglishWithTheSameArguments() {
        for (MessageKey key : MessageKey.values()) {
            assertThat(JapaneseMessages.TEXTS).as(key.name()).containsKey(key);
            assertThat(EnglishMessages.TEXTS).as(key.name()).containsKey(key);
            assertThat(placeholders(EnglishMessages.TEXTS.get(key)))
                    .as(key.name())
                    .isEqualTo(placeholders(JapaneseMessages.TEXTS.get(key)));
            assertThat(messages.text(key, Language.EN, "a", "b", "c", "d", "e"))
                    .as(key.name())
                    .isNotBlank();
        }
        assertThat(messages.fallbackKeys()).isEmpty();
    }

    @Test
    void englishTextsAreEnglish() {
        for (MessageKey key : MessageKey.values()) {
            String text = messages.text(key, Language.EN, "a", "b", "c", "d", "e");
            assertThat(text.codePoints()
                            .filter(cp -> cp >= 0x3000 && cp <= 0x9FFF)
                            .count())
                    .as(key.name() + ": " + text)
                    .isZero();
        }
        assertThat(messages.text(MessageKey.REPORT_RECONCILIATION_HEADING, Language.EN))
                .isEqualTo("## Reconciliation");
        assertThat(messages.text(MessageKey.SUMMARY, Language.EN, "OK", 3, 1234, "/out/run"))
                .isEqualTo("Summary: reconciliation OK, unresolved calls 3, unparsed files 1234, output /out/run");
        // MessageFormat の単一引用符は2つ重ねて書く（文の中には1つだけ出る）
        assertThat(messages.text(MessageKey.REPORT_METHOD_CSV_NOT_GUARDED, Language.EN))
                .contains("leading '.");
        assertThat(messages.text(MessageKey.REPORT_METHOD_CSV_GUARDED, Language.JA))
                .contains("先頭に ' を付けました");
    }

    @Test
    void languageIsChosenPerCall() {
        assertThat(messages.text(MessageKey.REPORT_FEATURES_HEADING, Language.JA))
                .isEqualTo("## 機能別の規模");
        assertThat(messages.text(MessageKey.REPORT_FEATURES_HEADING, Language.EN))
                .isEqualTo("## Size by feature");
        assertThat(Language.of("en")).isEqualTo(Language.EN);
        assertThat(Language.of("ja")).isEqualTo(Language.JA);
        assertThat(Language.EN.code()).isEqualTo("en");
        assertThatThrownBy(() -> Language.of("fr")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void missingEnglishFallsBackToJapaneseAndIsRecordedOnce() {
        Map<MessageKey, String> english = new EnumMap<>(EnglishMessages.TEXTS);
        english.remove(MessageKey.SUMMARY);
        english.remove(MessageKey.PROGRESS_REACH);
        Messages partial = new DefaultMessages(JapaneseMessages.TEXTS, english);

        assertThat(partial.text(MessageKey.SUMMARY, Language.EN, "OK", 0, 0, "x"))
                .startsWith("要約：");
        assertThat(partial.text(MessageKey.SUMMARY, Language.EN, "OK", 0, 0, "x"))
                .startsWith("要約：");
        partial.text(MessageKey.PROGRESS_REACH, Language.EN, 1, 2);
        assertThat(partial.text(MessageKey.PROGRESS_MEASURE, Language.EN, 1, 2)).startsWith("(1)");

        assertThat(partial.fallbackKeys()).containsExactly(MessageKey.SUMMARY, MessageKey.PROGRESS_REACH);
    }

    @Test
    void missingJapaneseIsAnInternalError() {
        Messages empty = new DefaultMessages(Map.of(), Map.of());

        assertThatThrownBy(() -> empty.text(MessageKey.SUMMARY, Language.JA)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> empty.text(MessageKey.SUMMARY, Language.EN)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void japaneseTableRejectsOtherLanguages() {
        assertThatThrownBy(() -> new JapaneseMessages().text(MessageKey.SUMMARY, Language.EN))
                .isInstanceOf(IllegalStateException.class);
    }
}
