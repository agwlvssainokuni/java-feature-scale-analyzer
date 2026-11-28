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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.core.FsaInputException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** pom.xml の読み取りのテスト（BR1.2、NFR10.4）。壊れた例はテストの中で文字列から作る。 */
class MavenModuleReaderTest {

    @TempDir
    Path temp;

    private Path pom(String content) throws IOException {
        Path file = temp.resolve("pom.xml");
        Files.writeString(file, content);
        return file;
    }

    @Test
    void readsOnlyProjectModulesModule() throws IOException {
        Path file = pom("""
                <?xml version="1.0" encoding="UTF-8"?>
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                  <parent><groupId>g</groupId><artifactId>p</artifactId><relativePath>../x</relativePath></parent>
                  <modules>
                    <module>core</module>
                    <module> web </module>
                    <!-- <module>commented</module> -->
                    <module>sub/pom.xml</module>
                  </modules>
                  <profiles>
                    <profile><modules><module>only-in-profile</module></modules></profile>
                  </profiles>
                  <build><modules><module>not-a-module</module></modules></build>
                </project>
                """);

        assertThat(MavenModuleReader.read(file, "pom.xml"))
                .containsExactly(
                        new MavenModuleReader.ModuleEntry("core", 5),
                        new MavenModuleReader.ModuleEntry("web", 6),
                        new MavenModuleReader.ModuleEntry("sub/pom.xml", 8));
    }

    @Test
    void pomWithoutModulesHasNone() throws IOException {
        assertThat(MavenModuleReader.read(pom("<project><artifactId>a</artifactId></project>"), "pom.xml"))
                .isEmpty();
    }

    @Test
    void externalEntityIsRejectedWithoutReadingIt() throws IOException {
        Path secret = temp.resolve("secret.txt");
        Files.writeString(secret, "SECRET");
        Path file = pom("""
                <?xml version="1.0"?>
                <!DOCTYPE project [<!ENTITY xxe SYSTEM "%s">]>
                <project><modules><module>&xxe;</module></modules></project>
                """.formatted(secret.toUri()));

        assertThatThrownBy(() -> MavenModuleReader.read(file, "pom.xml"))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.reason()).contains("DOCTYPE");
                    assertThat(e.reason()).doesNotContain("SECRET");
                    assertThat(e.item()).isEqualTo("pom.xml");
                    assertThat(e.line()).isEqualTo(2);
                });
    }

    @Test
    void doctypeAloneIsRejected() throws IOException {
        Path file = pom("""
                <?xml version="1.0"?>
                <!DOCTYPE project>
                <project><modules><module>core</module></modules></project>
                """);

        assertThatThrownBy(() -> MavenModuleReader.read(file, "pom.xml"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.fix()).contains("DOCTYPE"));
    }

    @Test
    void brokenXmlIsInputErrorWithLine() throws IOException {
        Path file = pom("<project>\n  <modules>\n    <module>core</modul>\n</project>\n");

        assertThatThrownBy(() -> MavenModuleReader.read(file, "pom.xml"))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.reason()).startsWith("pom.xml を XML として読めません");
                    assertThat(e.line()).isEqualTo(3);
                });
    }

    @Test
    void tooDeepNestingIsRejected() throws IOException {
        Path file = pom("<project>" + "<a>".repeat(64) + "</a>".repeat(64) + "</project>");

        assertThatThrownBy(() -> MavenModuleReader.read(file, "pom.xml"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("深すぎます"));
        assertThat(MavenModuleReader.read(
                        pom("<project>" + "<a>".repeat(63) + "</a>".repeat(63) + "</project>"), "pom.xml"))
                .isEmpty();
    }

    @Test
    void controlCharactersInMessagesAreEscaped() throws IOException {
        Path file = pom("<project>\n<modules>\n<module>a</module>\n</modules>\n<x\u0001/>\n</project>");

        assertThatThrownBy(() -> MavenModuleReader.read(file, "pom.xml"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).doesNotContain("\u0001"));
    }
}
