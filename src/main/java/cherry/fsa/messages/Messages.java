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

import java.util.List;
import org.jspecify.annotations.Nullable;

/** 表示とレポートの文言（C5、BR9.4・BR10.1）。 */
public interface Messages {

    /**
     * 鍵の文言を、引数を埋めて返す。
     *
     * @param key 鍵
     * @param language 言語
     * @param args 埋める値（{@code {0}} から順に。null は文字列の null として埋める）
     * @return 文言
     * @throws IllegalStateException 鍵に文言がないとき（内部エラー）
     */
    String text(MessageKey key, Language language, @Nullable Object... args);

    /**
     * 英語の文言が欠けていて日本語に戻した鍵（BR10.1。一度ずつ、起きた順）。Cli が MESSAGE_FALLBACK の診断にする。
     *
     * @return 日本語に戻した鍵（なければ空）
     */
    default List<MessageKey> fallbackKeys() {
        return List.of();
    }

    /**
     * 既定の実装（日本語と英語。--lang で選ぶ）を作る。
     *
     * @return 文言の部品
     */
    static Messages create() {
        return new DefaultMessages(JapaneseMessages.TEXTS, EnglishMessages.TEXTS);
    }
}
