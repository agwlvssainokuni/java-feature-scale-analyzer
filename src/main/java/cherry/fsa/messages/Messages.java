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

/** 表示とレポートの文言（C5、BR9.4）。 */
public interface Messages {

    /**
     * 鍵の文言を、引数を埋めて返す。
     *
     * @param key 鍵
     * @param language 言語
     * @param args 埋める値（{@code {0}} から順に）
     * @return 文言
     * @throws IllegalStateException 鍵に文言がないとき（内部エラー）
     */
    String text(MessageKey key, Language language, Object... args);

    /**
     * u1 の既定の実装（日本語だけ）を作る。
     *
     * @return 文言の部品
     */
    static Messages create() {
        return new JapaneseMessages();
    }
}
