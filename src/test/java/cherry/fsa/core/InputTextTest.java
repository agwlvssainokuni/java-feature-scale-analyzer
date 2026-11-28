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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/** 読み込みの入口のテスト（NFR10.3・NFR10.6、security-design.md 1）。大きなファイルと名前付きパイプはテストの中で一時ディレクトリに作る。 */
class InputTextTest {

    @TempDir
    Path temp;

    private Path write(String name, byte[] content) throws IOException {
        Path file = temp.resolve(name);
        Files.write(file, content);
        return file;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    @Test
    void readsExactlyTenMegabytes() throws IOException {
        byte[] content = new byte[InputText.MAX_BYTES];
        Arrays.fill(content, (byte) 'a');
        Path file = write("max.yaml", content);

        assertThat(InputText.readBytes(file, "--entrypoints")).hasSize(InputText.MAX_BYTES);
    }

    @Test
    void rejectsOneByteOverTenMegabytes() throws IOException {
        byte[] content = new byte[InputText.MAX_BYTES + 1];
        Arrays.fill(content, (byte) 'a');
        Path file = write("big.yaml", content);

        assertThatThrownBy(() -> InputText.readUtf8(file, "--entrypoints"))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.reason()).contains("大きすぎます");
                    assertThat(e.item()).isEqualTo("--entrypoints");
                    assertThat(e.file()).isEqualTo(file);
                    assertThat(e.fix()).contains("10 MB");
                });
    }

    @Test
    void rejectsMissingFileAndDirectory() {
        assertThatThrownBy(() -> InputText.readUtf8(temp.resolve("none.yaml"), "--config"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("ファイルがありません"));
        assertThatThrownBy(() -> InputText.readBytes(temp, "--config"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("通常のファイルではありません"));
    }

    @Test
    @Timeout(10)
    void rejectsNamedPipeWithoutBlocking() throws IOException, InterruptedException {
        // 名前付きパイプは、Windows のときだけ、作れなければ飛ばす（Linux と macOS では作れなければ失敗にする）
        Path pipe = temp.resolve("pipe.yaml");
        if (isWindows()) {
            Assumptions.abort("Windows には mkfifo がないため飛ばす");
        }
        Process process = new ProcessBuilder("mkfifo", pipe.toString())
                .redirectErrorStream(true)
                .start();
        assertThat(process.waitFor(5, TimeUnit.SECONDS)).isTrue();
        assertThat(process.exitValue()).as("mkfifo").isZero();

        assertThatThrownBy(() -> InputText.readUtf8(pipe, "--entrypoints"))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("通常のファイルではありません"));
    }

    @Test
    void followsSymbolicLinkToRegularFile() throws IOException {
        Path target = write("real.yaml", "a: 1\n".getBytes(StandardCharsets.UTF_8));
        Path link = temp.resolve("link.yaml");
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException e) {
            if (isWindows()) {
                Assumptions.abort("この Windows の環境では記号リンクを作れないため飛ばす: " + e);
            }
            throw e;
        }

        assertThat(InputText.readUtf8(link, "--entrypoints")).isEqualTo("a: 1\n");
    }

    @Test
    void skipsBomAndReadsUtf8() throws IOException {
        byte[] body = "名前: 値\n".getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);

        assertThat(InputText.readUtf8(write("bom.yaml", withBom), "--config")).isEqualTo("名前: 値\n");
        assertThat(InputText.readUtf8Lenient(write("bom.gradle", withBom), "settings.gradle"))
                .isEqualTo(new InputText.Decoded("名前: 値\n", false));
    }

    @Test
    void reportsLineOfFirstMalformedByte() throws IOException {
        byte[] content = "a: 1\nb: 2\nc: ÿ\n".getBytes(StandardCharsets.ISO_8859_1);
        Path file = write("broken.yaml", content);

        assertThatThrownBy(() -> InputText.readUtf8(file, "--entrypoints"))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.reason()).contains("UTF-8");
                    assertThat(e.line()).isEqualTo(3);
                    assertThat(e.fix()).contains("UTF-8");
                });
    }

    @Test
    void lenientReadingReplacesMalformedBytes() throws IOException {
        byte[] content = "include 'a'\n// ÿ\n".getBytes(StandardCharsets.ISO_8859_1);

        InputText.Decoded decoded = InputText.readUtf8Lenient(write("settings.gradle", content), "settings.gradle");

        assertThat(decoded.replaced()).isTrue();
        assertThat(decoded.text()).startsWith("include 'a'\n").contains("�");
    }

    @Test
    void readsBytesAsTheyAre() throws IOException {
        byte[] content = {'<', '?', 'x', (byte) 0xFF, '\r', '\n'};

        assertThat(InputText.readBytes(write("pom.xml", content), "pom.xml")).containsExactly(content);
    }
}
