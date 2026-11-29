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
import org.junit.jupiter.api.Test

class NoticeBuilderTest {

    private val tool = ToolNotice("Feature Scale Analyzer", "Copyright 2026 agwlvssainokuni")

    private val header = "module,version,license,chosenLicense,networkCapable,conditions,checkedAt"

    private val allowlist = listOf(
        header,
        "org.slf4j:slf4j-api,2.0.20,MIT,MIT,no,NOTICE に書く,2026-11-28",
        "ch.qos.logback:logback-core,1.6.6,EPL-2.0 OR LGPL-2.1-only,EPL-2.0,yes,変更しない,2026-11-28",
        "org.springframework:spring-core,7.1.0,Apache-2.0,Apache-2.0,yes,,2026-11-28",
        "org.springframework.boot:spring-boot-loader,4.2.0,Apache-2.0,Apache-2.0,no,,2026-11-29",
    )

    private val dependencies = listOf(
        BundledDependency(
            "org.springframework",
            "spring-core",
            "7.1.0",
            PomInfo(name = "Spring Core", url = "https://github.com/spring-projects/spring-framework"),
            listOf(
                CopiedNoticeFile("META-INF/licenses/org.springframework/spring-core/notice.txt", "Spring Framework"),
                CopiedNoticeFile("META-INF/licenses/org.springframework/spring-core/license.txt", "Apache"),
            ),
        ),
        BundledDependency(
            "org.slf4j",
            "slf4j-api",
            "2.0.20",
            PomInfo(name = "SLF4J API Module", url = "http://www.slf4j.org"),
            listOf(CopiedNoticeFile("META-INF/licenses/org.slf4j/slf4j-api/LICENSE.txt", "Copyright (c) 2004 QOS.ch")),
        ),
        BundledDependency(
            "ch.qos.logback",
            "logback-core",
            "1.6.6",
            PomInfo(scmUrl = "https://github.com/qos-ch/logback"),
            emptyList(),
        ),
        BundledDependency("org.springframework.boot", "spring-boot-loader", "4.2.0", PomInfo.EMPTY, emptyList()),
    )

    private fun input(lines: List<String> = allowlist, deps: List<BundledDependency> = dependencies) =
        NoticeInput(
            tool,
            Allowlist.parse(lines),
            deps,
            mapOf(Allowlist.BOOT_LOADER_MODULE to "4.2.0"),
        )

    @Test
    fun `ツールの告知の後に依存を座標の辞書順に並べ、LF だけで書く`() {
        val result = NoticeBuilder.build(input())

        assertThat(result.warnings).isEmpty()
        assertThat(result.text)
            .startsWith("Feature Scale Analyzer\nCopyright 2026 agwlvssainokuni\n\n")
            .doesNotContain("\r")
            .endsWith("\n")
        val order = listOf(
            "ch.qos.logback:logback-core:1.6.6",
            "org.slf4j:slf4j-api:2.0.20",
            "org.springframework.boot:spring-boot-loader:4.2.0",
            "org.springframework:spring-core:7.1.0",
        ).map { result.text.indexOf("\n$it\n") }
        assertThat(order).doesNotContain(-1).isSorted()
    }

    @Test
    fun `依存ごとに名前・選んだライセンス・入手先・写したファイルを書く`() {
        val text = NoticeBuilder.build(input()).text

        assertThat(text).contains(
            """
            ch.qos.logback:logback-core:1.6.6
              Name: logback-core
              License: EPL-2.0 (chosen from: EPL-2.0 OR LGPL-2.1-only)
              License text: META-INF/licenses/EPL-2.0.txt
              Source: https://github.com/qos-ch/logback
              The source code of this component is available under the EPL-2.0
              from the source location above.
              Copied files: none (the original JAR contains no license or notice file)
            """.trimIndent()
        )
        assertThat(text).contains(
            """
            org.slf4j:slf4j-api:2.0.20
              Name: SLF4J API Module
              License: MIT
              License text: META-INF/licenses/MIT.txt
              Source: http://www.slf4j.org
              Copyright: see the copied license file(s) listed below
              Copied files:
                META-INF/licenses/org.slf4j/slf4j-api/LICENSE.txt
            """.trimIndent()
        )
        assertThat(text).contains(
            "  Copied files:\n" +
                "    META-INF/licenses/org.springframework/spring-core/license.txt\n" +
                "    META-INF/licenses/org.springframework/spring-core/notice.txt\n"
        )
        assertThat(text).contains("  Source: Maven Central, org.springframework.boot:spring-boot-loader:4.2.0\n")
    }

    @Test
    fun `一覧の行を1つ変えると NOTICE が変わる`() {
        val changed = allowlist.map {
            it.replace("ch.qos.logback:logback-core,1.6.6,EPL-2.0 OR LGPL-2.1-only", "ch.qos.logback:logback-core,1.6.6,EPL-2.0")
        }

        val before = NoticeBuilder.build(input()).text
        val after = NoticeBuilder.build(input(lines = changed)).text

        assertThat(after).isNotEqualTo(before)
        assertThat(after).contains("  License: EPL-2.0\n  License text: META-INF/licenses/EPL-2.0.txt")
    }

    @Test
    fun `一覧の版と解決した版が違えば失敗する`() {
        val changed = allowlist.map { it.replace("org.slf4j:slf4j-api,2.0.20", "org.slf4j:slf4j-api,2.0.19") }

        assertThat(problemsOf(input(lines = changed)))
            .containsExactly("版が一覧と違います: org.slf4j:slf4j-api（一覧: 2.0.19、実際: 2.0.20）")
    }

    @Test
    fun `GPL を選んだ行があれば失敗する`() {
        val changed = allowlist.map { it.replace("MIT,MIT,no", "GPL-2.0-only,GPL-2.0-only,no") }

        assertThat(problemsOf(input(lines = changed)))
            .containsExactly("許可していないライセンスを選んでいます: org.slf4j:slf4j-api（GPL-2.0-only。選べるのは Apache-2.0・EPL-2.0・MIT）")
    }

    @Test
    fun `一覧にない依存と、一覧にあって解決されない依存で失敗する`() {
        val extra = BundledDependency("org.example", "extra", "1.0", PomInfo.EMPTY, emptyList())
        val deps = dependencies.filterNot { it.artifact == "logback-core" } + extra

        assertThat(problemsOf(input(deps = deps))).containsExactly(
            "一覧にない依存です: org.example:extra:1.0",
            "一覧にあるのに解決されない依存です: ch.qos.logback:logback-core:1.6.6",
        )
    }

    @Test
    fun `起動の部品の版が Spring Boot の版と違えば失敗する`() {
        val changed = allowlist.map { it.replace("spring-boot-loader,4.2.0", "spring-boot-loader,4.1.0") }
        val deps = dependencies.map { if (it.artifact == "spring-boot-loader") it.copy(version = "4.1.0") else it }

        assertThat(problemsOf(input(lines = changed, deps = deps))).containsExactly(
            "版が合っていません: org.springframework.boot:spring-boot-loader（一覧: 4.1.0、合わせる版: 4.2.0）"
        )
    }

    @Test
    fun `MIT の依存の著作権の表示を見つけられなければ警告を出し、元の配布物を参照させる`() {
        val deps = dependencies.map {
            if (it.artifact == "slf4j-api") it.copy(pom = PomInfo(url = "http://www.slf4j.org"), copiedFiles = emptyList()) else it
        }

        val result = NoticeBuilder.build(input(deps = deps))

        assertThat(result.warnings).containsExactly("MIT の依存の著作権の表示を見つけられません（元の配布物を参照と書きます）: org.slf4j:slf4j-api")
        assertThat(result.text).contains("  Copyright: see the original distribution: http://www.slf4j.org\n")
    }

    @Test
    fun `依存の並びが変わっても同じ NOTICE になる`() {
        assertThat(NoticeBuilder.build(input(deps = dependencies.reversed())).text)
            .isEqualTo(NoticeBuilder.build(input()).text)
    }

    private fun problemsOf(input: NoticeInput): List<String> {
        val error = runCatching { NoticeBuilder.build(input) }.exceptionOrNull()
        assertThat(error).isInstanceOf(NoticeException::class.java)
        return (error as NoticeException).problems
    }
}
