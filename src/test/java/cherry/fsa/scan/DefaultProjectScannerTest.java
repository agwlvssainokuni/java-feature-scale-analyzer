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

import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInputException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

class DefaultProjectScannerTest {

    private final ProjectScanner scanner = new DefaultProjectScanner();

    @TempDir
    Path temp;

    private Path write(Path root, String relative) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "class X {}\n");
        return file;
    }

    private static List<String> paths(ScanResult result) {
        return result.sourceFiles().stream().map(SourceFile::relativePath).toList();
    }

    /** 記号リンクを作る。作れない環境（Windows で権限がないなど）では、理由を残してテストを飛ばす。 */
    private static void symlink(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            Assumptions.abort("この環境では記号リンクを作れないため飛ばす: " + e);
        }
    }

    @Test
    void excludesBuildTargetAndSrcTest() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/main/java/a/A.java");
        write(root, "build/generated/G.java");
        write(root, "sub/target/T.java");
        write(root, "src/test/java/a/ATest.java");
        write(root, "src/main/resources/readme.txt");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("src/main/java/a/A.java");
        assertThat(result.modules()).containsExactly(new Module(".", Module.BuildSystem.NONE));
        assertThat(result.sourceFiles().getFirst().absolutePath()).isAbsolute().exists();
    }

    @Test
    void pathsUseSlashAndAreSorted() throws IOException {
        Path root = temp.resolve("project");
        write(root, "b/Z.java");
        write(root, "a/b/C.java");
        write(root, "a/B.java");
        write(root, "a-x/A.java");

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("a-x/A.java", "a/B.java", "a/b/C.java", "b/Z.java");
        assertThat(paths(result)).allSatisfy(p -> assertThat(p).doesNotContain("\\"));
    }

    @Test
    void includeTestsKeepsSrcTest() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/test/java/a/ATest.java");

        ScanResult result = scanner.scan(new ScanRequest(root, List.of(), List.of(), List.of(), true));

        assertThat(paths(result)).containsExactly("src/test/java/a/ATest.java");
    }

    @Test
    void missingRootIsInputError() {
        assertThatThrownBy(() -> scanner.scan(ScanRequest.of(temp.resolve("nothing"))))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.item()).isEqualTo("--project-root");
                    assertThat(e.reason()).contains("存在しません");
                    assertThat(e.fix()).isNotBlank();
                });
    }

    @Test
    void fileAsRootIsInputError() throws IOException {
        Path file = write(temp, "A.java");

        assertThatThrownBy(() -> scanner.scan(ScanRequest.of(file)))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("ディレクトリではありません"));
    }

    @Test
    void doesNotFollowSymlinkOutsideRoot() throws IOException {
        Path root = temp.resolve("project");
        write(root, "src/A.java");
        Path outside = temp.resolve("outside");
        write(outside, "Secret.java");
        symlink(root.resolve("src/link"), outside);

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("src/A.java");
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.SYMLINK_SKIPPED);
            assertThat(d.relativePath()).isEqualTo("src/link");
        });
    }

    @Test
    @Timeout(10)
    void stopsOnSymlinkCycle() throws IOException {
        Path root = temp.resolve("project");
        write(root, "a/A.java");
        symlink(root.resolve("a/loop"), root.resolve("a"));

        ScanResult result = scanner.scan(ScanRequest.of(root));

        assertThat(paths(result)).containsExactly("a/A.java");
        assertThat(result.diagnostics()).extracting(d -> d.kind()).containsOnly(DiagnosticKind.SYMLINK_SKIPPED);
    }

    @Test
    void rejectsU4OptionsInU1() {
        assertThatThrownBy(() -> scanner.scan(new ScanRequest(temp, List.of("core"), List.of(), List.of(), false)))
                .isInstanceOf(cherry.fsa.core.FsaInternalException.class);
    }
}
