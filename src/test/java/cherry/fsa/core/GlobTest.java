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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** glob のテスト（BR2.1、NFR4.2）。OS によらず同じ結果になる。 */
class GlobTest {

    @ParameterizedTest(name = "{0} ~ {1} -> {2}")
    @CsvSource({
        "**/build/**, build, true",
        "**/build/**, build/G.java, true",
        "**/build/**, a/build/x/G.java, true",
        "**/build/**, src/main/java/com/example/build, true",
        "**/build/**, rebuild/A.java, false",
        "**/build/**, a/Build/A.java, false",
        "**/generated/**, src/generated/A.java, true",
        "**/*.java, A.java, true",
        "**/*.java, a/b/A.java, true",
        "**/*.java, a/b/A.java.txt, false",
        "src/*.java, src/A.java, true",
        "src/*.java, src/a/A.java, false",
        "src/?.java, src/A.java, true",
        "src/?.java, src/AB.java, false",
        "a/**/b, a/b, true",
        "a/**/b, a/x/y/b, true",
        "a/**/b, a/x/y/bb, false",
        "a/**, a, true",
        "a/**, a/b/c, true",
        "a/**, ab/c, false",
        "**, x/y, true",
        "**/common/**/*.java, cherry/common/util/Strings.java, true",
        "a.b/c+d, a.b/c+d, true",
        "a.b/c+d, aXb/c+d, false",
    })
    void matchesRelativePaths(String pattern, String path, boolean expected) {
        assertThat(Glob.compile(pattern).matches(path)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a/[ab].java", "{a,b}/**", "a\\b", "a//b", "/a", "a/", "a**/b", "**x"})
    void rejectsUnsupportedSyntax(String pattern) {
        assertThatThrownBy(() -> Glob.compile(pattern)).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"**/build/**", "src/*.java"})
    void keepsTheWrittenPattern(String pattern) {
        assertThat(Glob.compile(pattern).pattern()).isEqualTo(pattern);
        assertThat(Glob.compile(pattern)).hasToString(pattern);
    }
}
