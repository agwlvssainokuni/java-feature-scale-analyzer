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

class MitCopyrightTest {

    private val mitBodyOnly = """
        Permission is hereby granted, free of charge, to any person obtaining a copy
        The above copyright notice and this permission notice shall be included in
        AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
    """.trimIndent()

    private val source = "https://example.org/lib"

    @Test
    fun `写した告知のファイルに著作権の表示があればそれで足りる`() {
        val copied = listOf(
            CopiedNoticeFile("META-INF/licenses/a/b/LICENSE.txt", "Copyright (c) 2004-2023 QOS.ch\n\n$mitBodyOnly"),
            CopiedNoticeFile("META-INF/licenses/a/b/NOTICE", "nothing here"),
        )

        val copyright = MitCopyright.decide(copied, PomInfo(organizationName = "Org"), source)

        assertThat(copyright).isEqualTo(MitCopyright.InBundledFiles(listOf("META-INF/licenses/a/b/LICENSE.txt")))
    }

    @Test
    fun `告知のファイルに表示がなければ pom の組織の名前を先に使う`() {
        val copied = listOf(CopiedNoticeFile("META-INF/licenses/a/b/LICENSE", mitBodyOnly))

        val copyright = MitCopyright.decide(
            copied,
            PomInfo(organizationName = "Example Org", developerNames = listOf("Alice")),
            source,
        )

        assertThat(copyright).isEqualTo(MitCopyright.FromOrganization("Example Org"))
        assertThat(copyright.noticeLine()).isEqualTo("Copyright (c) Example Org")
    }

    @Test
    fun `組織がなければ開発者の名前を pom の順に使う`() {
        val copyright = MitCopyright.decide(emptyList(), PomInfo(developerNames = listOf("Alice", "Bob")), source)

        assertThat(copyright.noticeLine()).isEqualTo("Copyright (c) Alice, Bob")
    }

    @Test
    fun `どれもなければ元の配布物を参照させる`() {
        val copyright = MitCopyright.decide(emptyList(), PomInfo.EMPTY, source)

        assertThat(copyright).isEqualTo(MitCopyright.SeeOriginal(source))
        assertThat(copyright.noticeLine()).isEqualTo("see the original distribution: https://example.org/lib")
    }

    @Test
    fun `著作権の表示の行のいろいろな形`() {
        assertThat(MitCopyright.hasCopyrightLine("Copyright 2004-present by the Checker Framework developers")).isTrue()
        assertThat(MitCopyright.hasCopyrightLine("  copyright © Someone")).isTrue()
        assertThat(MitCopyright.hasCopyrightLine(mitBodyOnly)).isFalse()
    }
}
