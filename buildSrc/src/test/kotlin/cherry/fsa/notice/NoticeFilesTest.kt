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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.api.Test

class NoticeFilesTest {

    @ParameterizedTest(name = "{0} は告知のファイル: {1}")
    @CsvSource(
        "META-INF/LICENSE, true",
        "META-INF/license.txt, true",
        "META-INF/NOTICE.md, true",
        "META-INF/notice.txt, true",
        "META-INF/FastDoubleParser-LICENSE, true",
        "META-INF/deep/dir/Apache-License-2.0.txt, true",
        "META-INF/versions/9/LICENSE, false",
        "META-INF/License.class, false",
        "META-INF/MANIFEST.MF, false",
        "LICENSE, false",
        "org/example/license/Reader.txt, false",
    )
    fun `告知のファイルの一致の規則`(entryName: String, expected: Boolean) {
        assertThat(NoticeFiles.isNoticeEntry(entryName, isDirectory = false)).isEqualTo(expected)
    }

    @Test
    fun `ディレクトリの項目は告知のファイルにしない`() {
        assertThat(NoticeFiles.isNoticeEntry("META-INF/licenses/", isDirectory = true)).isFalse()
        assertThat(NoticeFiles.isNoticeEntry("META-INF/license/", isDirectory = false)).isFalse()
    }

    @Test
    fun `写す先は META-INF からの相対パスのまま group と artifact の下に置く`() {
        assertThat(NoticeFiles.bundledPath("org.springframework", "spring-core", "META-INF/notice.txt"))
            .isEqualTo("META-INF/licenses/org.springframework/spring-core/notice.txt")
        assertThat(NoticeFiles.bundledPath("tools.jackson.core", "jackson-core", "META-INF/a/FastDoubleParser-LICENSE"))
            .isEqualTo("META-INF/licenses/tools.jackson.core/jackson-core/a/FastDoubleParser-LICENSE")
        assertThat(NoticeFiles.licenseTextPath("EPL-2.0")).isEqualTo("META-INF/licenses/EPL-2.0.txt")
    }

    @Test
    fun `META-INF の外の項目は写す先を決めない`() {
        assertThatThrownBy { NoticeFiles.bundledPath("a", "b", "LICENSE") }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `告知のファイルが 1 MB を超えれば失敗する`() {
        NoticeFiles.checkSize("a:b", "META-INF/LICENSE", NoticeFiles.MAX_NOTICE_FILE_BYTES)
        assertThatThrownBy { NoticeFiles.checkSize("a:b", "META-INF/LICENSE", NoticeFiles.MAX_NOTICE_FILE_BYTES + 1) }
            .isInstanceOf(NoticeException::class.java)
            .hasMessageContaining("大きすぎます")
    }
}
