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
package cherry.fsa.scan;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** settings.gradle(.kts) の読み取りのテスト（BR1.3、functional-spec.md ST1）。 */
class GradleSettingsReaderTest {

    @TempDir
    Path temp;

    private GradleSettingsReader.Result read(String name, String content) throws IOException {
        Path file = temp.resolve(name);
        Files.writeString(file, content);
        return GradleSettingsReader.read(file, name);
    }

    @Test
    void kotlinIncludeWithIntermediateProjects() throws IOException {
        GradleSettingsReader.Result result = read("settings.gradle.kts", """
                rootProject.name = "demo"
                include(":core", ":web:api")
                include(
                    "tools",
                    "a:b:c",
                )
                """);

        assertThat(result.modulePaths()).containsExactly("core", "web", "web/api", "tools", "a", "a/b", "a/b/c");
        assertThat(result.incomplete()).isFalse();
        assertThat(result.incompleteLine()).isNull();
    }

    @Test
    void groovyIncludeWithoutParentheses() throws IOException {
        GradleSettingsReader.Result result = read("settings.gradle", """
                rootProject.name = 'demo'
                include 'core'
                include 'web', ':web:api',
                        "batch"
                println 'not a module'
                """);

        assertThat(result.modulePaths()).containsExactly("core", "web", "web/api", "batch");
        assertThat(result.incomplete()).isFalse();
    }

    @Test
    void groovyIncludesSeparatedBySemicolonsAreAllRead() throws IOException {
        // 入力の読み込みのコードのレビューの申し送り：セミコロンで区切った2つめの include を、1つめの引数として読まない
        GradleSettingsReader.Result result = read("settings.gradle", """
                include 'a'; include 'b'
                include 'c', 'd'; include ':e:f'
                """);

        assertThat(result.modulePaths()).containsExactly("a", "b", "c", "d", "e", "e/f");
        assertThat(result.incomplete()).isFalse();
    }

    @Test
    void includeFlatIsReportedAsIncomplete() throws IOException {
        // includeFlat は対象ルートの外の隣のディレクトリを指すので拾わず、拾えない書き方として警告にする
        GradleSettingsReader.Result result = read("settings.gradle", """
                include 'core'
                includeFlat 'sibling'
                """);

        assertThat(result.modulePaths()).containsExactly("core");
        assertThat(result.incomplete()).isTrue();
        assertThat(result.incompleteLine()).isEqualTo(2);
    }

    @Test
    void commentsAreIgnoredButCommentMarkersInStringsAreNot() throws IOException {
        GradleSettingsReader.Result result = read("settings.gradle.kts", """
                // include("commented")
                /* include("block")
                   include("block2") */
                include("a") // trailing
                val url = "x // not a comment"; include("b")
                include('it\\'s')
                val text = "a /* not a comment */ b"; include("c")
                """);

        assertThat(result.modulePaths()).containsExactly("a", "b", "it's", "c");
        assertThat(result.incomplete()).isFalse();
    }

    @Test
    void variablesLoopsIncludeBuildAndProjectDirAreIncomplete() throws IOException {
        GradleSettingsReader.Result variable = read("settings.gradle.kts", """
                include("core")
                val name = "web"
                include(name)
                """);
        GradleSettingsReader.Result dollar = read("settings.gradle", "include \"core\", \"${prefix}-web\"\n");
        GradleSettingsReader.Result includeBuild =
                read("settings.gradle.kts", "includeBuild(\"../lib\")\ninclude(\"core\")\n");
        GradleSettingsReader.Result projectDir =
                read("settings.gradle", "include 'core'\nproject(':core').projectDir = file('modules/core')\n");
        GradleSettingsReader.Result loop = read("settings.gradle.kts", "listOf(\"a\").forEach { include(it) }\n");

        assertThat(variable.modulePaths()).containsExactly("core");
        assertThat(variable.incompleteLine()).isEqualTo(3);
        assertThat(dollar.modulePaths()).containsExactly("core");
        assertThat(dollar.incomplete()).isTrue();
        assertThat(includeBuild.incompleteLine()).isEqualTo(1);
        assertThat(includeBuild.modulePaths()).containsExactly("core");
        assertThat(projectDir.incompleteLine()).isEqualTo(2);
        assertThat(loop.incomplete()).isTrue();
        assertThat(loop.modulePaths()).isEmpty();
    }

    @Test
    void malformedBytesAreReplacedAndMarkedIncomplete() throws IOException {
        Path file = temp.resolve("settings.gradle");
        byte[] head = "include 'core'\n// ".getBytes(StandardCharsets.UTF_8);
        byte[] content = new byte[head.length + 2];
        System.arraycopy(head, 0, content, 0, head.length);
        content[head.length] = (byte) 0xFF;
        content[head.length + 1] = '\n';
        Files.write(file, content);

        GradleSettingsReader.Result result = GradleSettingsReader.read(file, "settings.gradle");

        assertThat(result.modulePaths()).containsExactly("core");
        assertThat(result.incomplete()).isTrue();
    }

    @Test
    void emptyOrBadIncludeIsIncomplete() throws IOException {
        assertThat(read("settings.gradle.kts", "include()\n").incomplete()).isTrue();
        assertThat(read("settings.gradle.kts", "include(\"a::b\")\n").incomplete())
                .isTrue();
        assertThat(read("settings.gradle.kts", "include(\":\")\n").incomplete()).isTrue();
        assertThat(read("settings.gradle.kts", "rootProject.name = \"x\"\n").modulePaths())
                .isEmpty();
    }
}
