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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 値の加工のテスト（NFR10.7、security-design.md 6）。
 *
 * <p>制御文字と双方向の制御の文字はソースに直接もエスケープでも書かず（整形で文字に戻り、エディタで見えなくなるため）、コードポイントから作る。
 */
class DisplayTextTest {

    private static String chars(int... codePoints) {
        return new String(codePoints, 0, codePoints.length);
    }

    @Test
    void keepsOrdinaryText() {
        assertThat(DisplayText.quote("cherry.app.Order#place(java.lang.String) 受注"))
                .isEqualTo("cherry.app.Order#place(java.lang.String) 受注");
        assertThat(DisplayText.quote(null)).isEmpty();
    }

    @Test
    void escapesControlCharactersNewlinesAndTabs() {
        String value = "a" + chars(0x1B) + "[31mb" + chars(0x0A) + "c" + chars(0x09) + "d" + chars(0x7F) + "e"
                + chars(0x85) + chars(0x00);

        assertThat(DisplayText.quote(value)).isEqualTo("a\\u001B[31mb\\u000Ac\\u0009d\\u007Fe\\u0085\\u0000");
    }

    @Test
    void escapesLineSeparatorsAndBidiControls() {
        String value = "x" + chars(0x2028) + "y" + chars(0x2029) + "z" + chars(0x202E) + "evil"
                + chars(0x2066, 0x2069, 0x200E, 0x200F, 0x061C, 0x202A);

        assertThat(DisplayText.quote(value))
                .isEqualTo("x\\u2028y\\u2029z\\u202Eevil\\u2066\\u2069\\u200E\\u200F\\u061C\\u202A");
    }

    @Test
    void truncatesAtTwoHundredCodePoints() {
        String value = "あ".repeat(199) + chars(0x1F600, 0x1F600);

        String quoted = DisplayText.quote(value);

        assertThat(quoted).isEqualTo("あ".repeat(199) + chars(0x1F600) + "…");
        assertThat(DisplayText.quote("a".repeat(200))).isEqualTo("a".repeat(200));
    }

    @Test
    void truncatesBeforeEscaping() {
        String value = chars(0x0A).repeat(250);

        assertThat(DisplayText.quote(value)).isEqualTo("\\u000A".repeat(200) + "…");
    }
}
