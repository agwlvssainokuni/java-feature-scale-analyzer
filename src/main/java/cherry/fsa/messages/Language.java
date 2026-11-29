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

import java.util.Locale;

/** 表示とレポートの言語（E1 の --lang。u5 で英語を足した）。 */
public enum Language {
    /** 日本語。 */
    JA,
    /** 英語（u5）。 */
    EN;

    /**
     * --lang の値（{@code ja} か {@code en}）から言語を選ぶ。
     *
     * @param code 言語の値（設定の確かめで ja・en だけに絞ったもの）
     * @return 言語
     * @throws IllegalArgumentException ja でも en でもないとき
     */
    public static Language of(String code) {
        return switch (code) {
            case "ja" -> JA;
            case "en" -> EN;
            default -> throw new IllegalArgumentException("unknown language: " + code);
        };
    }

    /**
     * --lang の値。
     *
     * @return {@code ja} か {@code en}
     */
    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }
}
