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

class PomInfoTest {

    @Test
    fun `自身の pom の名前・url・scm・組織・開発者を取り出す`() {
        val pom = PomInfo.parse(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <modelVersion>4.0.0</modelVersion>
              <name>  Example
                Library </name>
              <url>https://example.org/lib</url>
              <scm><url>https://github.com/example/lib</url></scm>
              <organization><name>Example Org</name></organization>
              <developers>
                <developer><id>a</id><name>Alice</name></developer>
                <developer><id>b</id></developer>
                <developer><name>Bob</name></developer>
              </developers>
            </project>
            """.trimIndent()
        )

        assertThat(pom).isEqualTo(
            PomInfo(
                name = "Example Library",
                url = "https://example.org/lib",
                scmUrl = "https://github.com/example/lib",
                organizationName = "Example Org",
                developerNames = listOf("Alice", "Bob"),
            )
        )
    }

    @Test
    fun `親の pom の要素は使わない`() {
        val pom = PomInfo.parse(
            """
            <project>
              <parent>
                <groupId>org.example</groupId>
                <artifactId>parent</artifactId>
                <url>https://example.org/parent</url>
                <organization><name>Parent Org</name></organization>
              </parent>
              <artifactId>child</artifactId>
              <build><url>https://example.org/not-this</url></build>
            </project>
            """.trimIndent()
        )

        assertThat(pom).isEqualTo(PomInfo.EMPTY)
    }

    @Test
    fun `親をたどらないと決まらないプロパティを含む値はないものとする`() {
        val pom = PomInfo.parse(
            """
            <project>
              <name>${'$'}{project.groupId}:${'$'}{project.artifactId}</name>
              <url>https://github.com/javaparser</url>
              <scm><url>${'$'}{scm.base}/repo</url></scm>
            </project>
            """.trimIndent()
        )

        assertThat(pom).isEqualTo(PomInfo(url = "https://github.com/javaparser"))
    }

    @Test
    fun `DTD のある pom と XML でない内容は読まない`() {
        assertThatThrownBy {
            PomInfo.parse(
                """
                <?xml version="1.0"?>
                <!DOCTYPE project [<!ENTITY x SYSTEM "file:///etc/passwd">]>
                <project><name>&x;</name></project>
                """.trimIndent()
            )
        }.isInstanceOf(NoticeException::class.java)
        assertThatThrownBy { PomInfo.parse("not xml") }.isInstanceOf(NoticeException::class.java)
        assertThatThrownBy { PomInfo.parse("<metadata/>") }
            .isInstanceOf(NoticeException::class.java)
            .hasMessageContaining("project ではありません")
    }
}
