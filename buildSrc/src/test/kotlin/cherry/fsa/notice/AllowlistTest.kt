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
package cherry.fsa.notice

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class AllowlistTest {

    private val header = "module,version,license,chosenLicense,networkCapable,conditions,checkedAt"

    @Test
    fun `一覧の行を読み、座標を group と artifact に分ける`() {
        val rows = Allowlist.parse(
            listOf(
                header,
                "org.slf4j:slf4j-api,2.0.20,MIT,MIT,no,NOTICE に書く,2026-11-28",
                "",
                "info.picocli:picocli,4.7.7,Apache-2.0,Apache-2.0,no,,2026-11-28",
            )
        )

        assertThat(rows).hasSize(2)
        assertThat(rows[0].group).isEqualTo("org.slf4j")
        assertThat(rows[0].artifact).isEqualTo("slf4j-api")
        assertThat(rows[0].chosenLicense).isEqualTo("MIT")
        assertThat(rows[1].conditions).isEmpty()
    }

    @Test
    fun `見出しが違えば失敗する`() {
        assertThatThrownBy { Allowlist.parse(listOf("module,version,license", "a:b,1,MIT")) }
            .isInstanceOf(NoticeException::class.java)
            .hasMessageContaining("見出しが違います")
    }

    @Test
    fun `列の数の違いと座標の形の誤りと重複をまとめて示す`() {
        val error = runCatching {
            Allowlist.parse(
                listOf(
                    header,
                    "a:b,1,MIT,MIT,no",
                    "no-colon,1,MIT,MIT,no,,2026-11-29",
                    "x:y,1,MIT,MIT,no,,2026-11-29",
                    "x:y,2,MIT,MIT,no,,2026-11-29",
                )
            )
        }.exceptionOrNull()

        assertThat(error).isInstanceOf(NoticeException::class.java)
        assertThat((error as NoticeException).problems)
            .hasSize(3)
            .anySatisfy { assertThat(it).contains("列の数が違います") }
            .anySatisfy { assertThat(it).contains("group:artifact の形") }
            .anySatisfy { assertThat(it).contains("同じ座標の行が2つ以上あります: x:y") }
    }

    @Test
    fun `GPL を選んだ行と空の行を問題にし、許可したライセンスは通す`() {
        val rows = Allowlist.parse(
            listOf(
                header,
                "a:apache,1,Apache-2.0,Apache-2.0,no,,2026-11-29",
                "a:epl,1,EPL-2.0 OR LGPL-2.1-only,EPL-2.0,no,,2026-11-29",
                "a:gpl,1,GPL-3.0-only,GPL-3.0-only,no,,2026-11-29",
                "a:empty,1,MIT,,no,,2026-11-29",
            )
        )

        assertThat(Allowlist.licenseProblems(rows))
            .containsExactly(
                "選んだライセンス（chosenLicense）が空です: a:empty",
                "許可していないライセンスを選んでいます: a:gpl（GPL-3.0-only。選べるのは Apache-2.0・EPL-2.0・MIT）",
            )
    }
}
