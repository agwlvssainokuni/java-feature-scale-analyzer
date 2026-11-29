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

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * TemplateFileWriter が使うファイル操作の小さな口（cicd-pipeline.md 2）。
 *
 * <p>本番は {@link java.nio.file.Files} をそのまま呼ぶ {@link #system()}。テストで差し替えて、ハードリンクの失敗と書き込みの失敗の分岐を通す。
 */
interface FileOps {

    /**
     * ファイルを作る（{@link Files#createFile}。umask に従う既定の権限）。
     *
     * @param path 作るファイル
     * @throws IOException 作れないとき（既にあれば {@link java.nio.file.FileAlreadyExistsException}）
     */
    void createFile(Path path) throws IOException;

    /**
     * 既にあるファイルに内容を書き、ディスクへ書き出す（force）。
     *
     * @param path ファイル
     * @param content 内容
     * @throws IOException 書けないとき
     */
    void write(Path path, byte[] content) throws IOException;

    /**
     * ハードリンクを作る（{@link Files#createLink}）。
     *
     * @param link 作る名前
     * @param existing 既にあるファイル
     * @throws IOException 作れないとき（名前が既にあれば {@link java.nio.file.FileAlreadyExistsException}）
     */
    void createLink(Path link, Path existing) throws IOException;

    /**
     * 出力のストリームを開く（{@link Files#newOutputStream}）。
     *
     * @param path ファイル
     * @param options 開き方
     * @return ストリーム
     * @throws IOException 開けないとき
     */
    OutputStream newOutputStream(Path path, OpenOption... options) throws IOException;

    /**
     * ファイルがあれば消す（{@link Files#deleteIfExists}）。
     *
     * @param path ファイル
     * @throws IOException 消せないとき
     */
    void delete(Path path) throws IOException;

    /**
     * {@link Files} をそのまま呼ぶ本番の実装。
     *
     * @return ファイル操作
     */
    static FileOps system() {
        return SystemFileOps.INSTANCE;
    }

    /** {@link Files} をそのまま呼ぶ実装。 */
    enum SystemFileOps implements FileOps {
        INSTANCE;

        @Override
        public void createFile(Path path) throws IOException {
            Files.createFile(path);
        }

        @Override
        public void write(Path path, byte[] content) throws IOException {
            try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
        }

        @Override
        public void createLink(Path link, Path existing) throws IOException {
            Files.createLink(link, existing);
        }

        @Override
        public OutputStream newOutputStream(Path path, OpenOption... options) throws IOException {
            return Files.newOutputStream(path, options);
        }

        @Override
        public void delete(Path path) throws IOException {
            Files.deleteIfExists(path);
        }
    }
}
