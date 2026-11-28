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

import org.junit.jupiter.api.Test;

class JapaneseMessagesTest {

    private final Messages messages = new JapaneseMessages();

    @Test
    void everyKeyHasText() {
        for (MessageKey key : MessageKey.values()) {
            assertThat(JapaneseMessages.hasText(key)).as(key.name()).isTrue();
            assertThat(messages.text(key, Language.JA, "a", "b", "c", "d"))
                    .as(key.name())
                    .isNotBlank();
        }
    }

    @Test
    void fillsArgumentsWithoutGroupingNumbers() {
        String text = messages.text(MessageKey.PROGRESS_MEASURE, Language.JA, 12345, 6);

        assertThat(text).isEqualTo("①規模計測が終わりました（ファイル 12345 件、メソッド 6 件）");
    }

    @Test
    void summaryCarriesStatusCountsAndOutput() {
        String text = messages.text(MessageKey.SUMMARY, Language.JA, "OK", 3, 0, "/tmp/out/run");

        assertThat(text).contains("総量の整合 OK", "未解決の呼び出し 3 件", "解析不可のファイル 0 件", "/tmp/out/run");
    }

    @Test
    void textsAreJapanese() {
        assertThat(messages.text(MessageKey.ERROR_INPUT, Language.JA, "x")).startsWith("入力の誤り");
        assertThat(messages.text(MessageKey.REPORT_RECONCILIATION_HEADING, Language.JA))
                .isEqualTo("## 総量の整合");
        assertThat(messages.text(MessageKey.REPORT_FEATURES_HEADING, Language.JA))
                .isEqualTo("## 機能別の規模");
    }

    @Test
    void createReturnsJapaneseImplementation() {
        assertThat(Messages.create().text(MessageKey.ERROR_MISSING_OPTION, Language.JA, "--project-root"))
                .isEqualTo("必須の引数がありません：--project-root");
    }
}
