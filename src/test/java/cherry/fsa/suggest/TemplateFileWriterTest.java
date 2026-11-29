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
package cherry.fsa.suggest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import cherry.fsa.core.FsaInputException;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 上書きしない書き出し（BR3.2、NFR11.2〜NFR11.4）のテスト。失敗の分岐は FileOps を差し替えて通す。 */
class TemplateFileWriterTest {

    private static final byte[] CONTENT = "features: []\n".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EXISTING = "existing\n".getBytes(StandardCharsets.UTF_8);

    @TempDir
    Path temp;

    private final List<String> warnings = new ArrayList<>();

    private TemplateFileWriter writer(FileOps ops) {
        return new TemplateFileWriter(ops, new Random(1), warnings::add);
    }

    private TemplateFileWriter writer() {
        return writer(FileOps.system());
    }

    /** 一時ファイルが残っていないこと。 */
    private void assertNoTempFiles() throws IOException {
        try (Stream<Path> files = Files.list(temp)) {
            assertThat(files.map(p -> p.getFileName().toString()))
                    .noneMatch(name -> name.startsWith(TemplateFileWriter.TEMP_PREFIX));
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    /** 記号リンクを作る。作れない Windows の環境だけ、理由を残して飛ばす（Linux と macOS では飛ばさない）。 */
    private static void symbolicLink(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException e) {
            if (!isWindows()) {
                throw e;
            }
            assumeTrue(false, "記号リンクを作る権限がない Windows の環境のため飛ばす: " + e);
        }
    }

    private static void assertAlreadyExists(Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(FsaInputException.class, e -> {
            assertThat(e.reason()).contains("既にあります");
            assertThat(e.item()).isEqualTo("--output");
            assertThat(e.fix()).contains("別の --output");
        });
    }

    @Test
    void newFileIsWrittenThroughTheHardLink() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");

        TemplateFileWriter.Route route = writer().writeNew(output, CONTENT);

        assertThat(route).isEqualTo(TemplateFileWriter.Route.HARD_LINK);
        assertThat(Files.readAllBytes(output)).isEqualTo(CONTENT);
        assertNoTempFiles();
        assertThat(warnings).isEmpty();
    }

    @Test
    void existingFileAndDirectoryAreNotOverwritten() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        Files.write(output, EXISTING);
        Path directory = Files.createDirectory(temp.resolve("dir"));

        assertAlreadyExists(() -> writer().writeNew(output, CONTENT));
        assertAlreadyExists(() -> writer().writeNew(directory, CONTENT));

        assertThat(Files.readAllBytes(output)).isEqualTo(EXISTING);
        assertNoTempFiles();
    }

    @Test
    void symbolicLinkToAnExistingFileIsNotFollowedOrReplaced() throws IOException {
        Path target = temp.resolve("target.yaml");
        Files.write(target, EXISTING);
        Path link = temp.resolve("link.yaml");
        symbolicLink(link, target);

        assertAlreadyExists(() -> writer().writeNew(link, CONTENT));

        assertThat(Files.isSymbolicLink(link)).isTrue();
        assertThat(Files.readAllBytes(target)).isEqualTo(EXISTING);
        assertNoTempFiles();
    }

    @Test
    void danglingSymbolicLinkIsTreatedAsAnExistingName() throws IOException {
        Path missing = temp.resolve("missing.yaml");
        Path link = temp.resolve("dangling.yaml");
        symbolicLink(link, missing);

        assertAlreadyExists(() -> writer().writeNew(link, CONTENT));

        assertThat(Files.isSymbolicLink(link)).isTrue();
        assertThat(missing).doesNotExist();
        assertNoTempFiles();
    }

    @Test
    void missingParentDirectoryIsAnInputError() {
        Path output = temp.resolve("no-such-dir/entrypoints.yaml");

        assertThatThrownBy(() -> writer().writeNew(output, CONTENT))
                .isInstanceOfSatisfying(
                        FsaInputException.class, e -> assertThat(e.reason()).contains("ディレクトリがありません"));
        assertThat(output.getParent()).doesNotExist();
    }

    @Test
    void relativePathWithoutParentUsesTheWorkingDirectory() {
        // 親のない相対パスでも、作業ディレクトリを親として決める（ここでは既にある名前で、書かずに入力の誤りになることを確かめる）
        Path existing = Path.of("build.gradle.kts");
        assumeTrue(Files.exists(existing), "作業ディレクトリがプロジェクトのルートのときだけ確かめる");

        assertAlreadyExists(() -> writer().writeNew(Path.of("build.gradle.kts"), CONTENT));
    }

    @Test
    void longFileNamesAreWrittenAndTooLongNamesAreInputErrors() throws IOException {
        Path longName = temp.resolve("e".repeat(120) + ".yaml");

        assertThat(writer().writeNew(longName, CONTENT)).isEqualTo(TemplateFileWriter.Route.HARD_LINK);
        assertThat(Files.readAllBytes(longName)).isEqualTo(CONTENT);

        Path tooLong = temp.resolve("e".repeat(300) + ".yaml");
        assertThatThrownBy(() -> writer().writeNew(tooLong, CONTENT)).isInstanceOf(FsaInputException.class);
        assertNoTempFiles();
    }

    @Test
    void failedHardLinkFallsBackToCreateNew() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        FileOps noLinks = new DelegatingOps() {
            @Override
            public void createLink(Path link, Path existing) throws IOException {
                throw new IOException("Operation not permitted");
            }
        };

        TemplateFileWriter.Route route = writer(noLinks).writeNew(output, CONTENT);

        assertThat(route).isEqualTo(TemplateFileWriter.Route.DIRECT);
        assertThat(Files.readAllBytes(output)).isEqualTo(CONTENT);
        assertNoTempFiles();
    }

    @Test
    void fileCreatedAfterTheCheckIsNotOverwrittenOnEitherRoute() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        // ハードリンクの経路：確かめの後に別のファイルができる
        FileOps raceThenLink = new DelegatingOps() {
            @Override
            public void createLink(Path link, Path existing) throws IOException {
                Files.write(link, EXISTING);
                super.createLink(link, existing);
            }
        };
        assertAlreadyExists(() -> writer(raceThenLink).writeNew(output, CONTENT));
        assertThat(Files.readAllBytes(output)).isEqualTo(EXISTING);
        assertNoTempFiles();

        // 直接書きの経路：確かめの後に別のファイルができ、ハードリンクも作れない
        Files.delete(output);
        FileOps raceWithoutLinks = new DelegatingOps() {
            @Override
            public void createLink(Path link, Path existing) throws IOException {
                Files.write(link, EXISTING);
                throw new UnsupportedOperationException("no hard links");
            }
        };
        assertAlreadyExists(() -> writer(raceWithoutLinks).writeNew(output, CONTENT));
        assertThat(Files.readAllBytes(output)).isEqualTo(EXISTING);
        assertNoTempFiles();
    }

    @Test
    void writeFailureLeavesNeitherTheTemporaryFileNorTheOutput() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        FileOps failingWrite = new DelegatingOps() {
            @Override
            public void write(Path path, byte[] content) throws IOException {
                Files.write(path, "partial".getBytes(StandardCharsets.UTF_8));
                throw new IOException("No space left on device");
            }
        };

        assertThatThrownBy(() -> writer(failingWrite).writeNew(output, CONTENT))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.reason()).contains("書き込めませんでした");
                    assertThat(e.file()).isEqualTo(output);
                });

        assertThat(output).doesNotExist();
        assertNoTempFiles();
    }

    @Test
    void directWriteFailureRemovesTheCreatedOutput() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        FileOps failingDirect = new DelegatingOps() {
            @Override
            public void createLink(Path link, Path existing) throws IOException {
                throw new java.nio.file.FileSystemException("cross-device link");
            }

            @Override
            public OutputStream newOutputStream(Path path, OpenOption... options) throws IOException {
                return new FilterOutputStream(super.newOutputStream(path, options)) {
                    @Override
                    public void write(byte[] b, int off, int len) throws IOException {
                        throw new IOException("disk full");
                    }
                };
            }
        };

        assertThatThrownBy(() -> writer(failingDirect).writeNew(output, CONTENT))
                .isInstanceOf(FsaInputException.class);

        assertThat(output).doesNotExist();
        assertNoTempFiles();
    }

    @Test
    void undeletableTemporaryFileIsReportedAsAWarning() throws IOException {
        Path output = temp.resolve("entrypoints.yaml");
        FileOps keepsTemp = new DelegatingOps() {
            @Override
            public void delete(Path path) throws IOException {
                throw new IOException("busy");
            }
        };

        assertThat(writer(keepsTemp).writeNew(output, CONTENT)).isEqualTo(TemplateFileWriter.Route.HARD_LINK);

        assertThat(warnings).singleElement().asString().startsWith("警告：一時ファイルを消せませんでした：");
    }

    @Test
    void outputPermissionsAreThoseOfAnOrdinaryNewFile() throws IOException {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "権限のテストは POSIX の OS だけ");
        Path reference = Files.createFile(temp.resolve("reference"));
        Path output = temp.resolve("entrypoints.yaml");

        writer().writeNew(output, CONTENT);

        Set<PosixFilePermission> expected = Files.getPosixFilePermissions(reference);
        assertThat(Files.getPosixFilePermissions(output)).isEqualTo(expected);
    }

    /** 本番の操作に任せ、一部だけを差し替える偽物の土台。 */
    private static class DelegatingOps implements FileOps {
        private final FileOps real = FileOps.system();

        @Override
        public void createFile(Path path) throws IOException {
            real.createFile(path);
        }

        @Override
        public void write(Path path, byte[] content) throws IOException {
            real.write(path, content);
        }

        @Override
        public void createLink(Path link, Path existing) throws IOException {
            real.createLink(link, existing);
        }

        @Override
        public OutputStream newOutputStream(Path path, OpenOption... options) throws IOException {
            return real.newOutputStream(path, options);
        }

        @Override
        public void delete(Path path) throws IOException {
            real.delete(path);
        }
    }
}
