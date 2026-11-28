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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;

/**
 * 信頼できない入力のファイルを、大きさの上限つきで読む唯一の入口（NFR10.3・NFR10.6、security-design.md 1）。
 *
 * <p>定義ファイル・設定ファイル・ビルド定義（pom.xml・settings.gradle(.kts)）はこれを通して読む。記号リンクは辿ってよいが、辿った先が通常のファイルでなければ（ディレクトリ・名前付きパイプ・デバイス）入力の誤りにする。大きさは
 * {@code Files.size} に頼らず、読みながら数えて {@value #MAX_BYTES} バイトを超えた時点で読むのをやめる。
 */
public final class InputText {

    /** 読むファイルの大きさの上限（10 MB）。 */
    public static final int MAX_BYTES = 10 * 1024 * 1024;

    private static final int CHUNK_BYTES = 64 * 1024;

    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /**
     * 読めないバイトを置き換えて読んだ本文。
     *
     * @param text 本文（先頭の BOM を除いたもの）
     * @param replaced 読めないバイトを置き換えたか
     */
    public record Decoded(String text, boolean replaced) {
        public Decoded {
            Objects.requireNonNull(text, "text");
        }
    }

    private InputText() {}

    /**
     * 大きさの上限つきでバイト列を読む（pom.xml に使う）。
     *
     * @param path ファイル
     * @param item 誤りの表示に使う項目の名前（例：{@code --entrypoints}）
     * @return バイト列
     * @throws FsaInputException ない・通常のファイルでない・大きすぎる・読めないとき
     */
    public static byte[] readBytes(Path path, String item) {
        Objects.requireNonNull(path, "path");
        BasicFileAttributes attributes;
        try {
            attributes = Files.readAttributes(path, BasicFileAttributes.class);
        } catch (NoSuchFileException e) {
            throw new FsaInputException(path, null, item, "ファイルがありません。", "存在するファイルを指定してください（" + item + "）。", e);
        } catch (IOException e) {
            throw unreadable(path, item, e);
        }
        if (!attributes.isRegularFile()) {
            throw new FsaInputException(
                    path, null, item, "通常のファイルではありません（ディレクトリ・名前付きパイプ・デバイスは読めません）。", "通常のファイルを指定してください（" + item + "）。");
        }
        try (InputStream in = Files.newInputStream(path)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[CHUNK_BYTES];
            long total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > MAX_BYTES) {
                    throw new FsaInputException(
                            path,
                            null,
                            item,
                            "ファイルが大きすぎます（上限は 10 MB = " + MAX_BYTES + " バイト）。",
                            "ファイルを 10 MB 以下にしてください。");
                }
                buffer.write(chunk, 0, read);
            }
            return buffer.toByteArray();
        } catch (IOException e) {
            throw unreadable(path, item, e);
        }
    }

    /**
     * 大きさの上限つきで読み、UTF-8 として厳密に読む（定義ファイル・設定ファイル。先頭の BOM は読み飛ばす）。
     *
     * @param path ファイル
     * @param item 誤りの表示に使う項目の名前
     * @return 本文
     * @throws FsaInputException {@link #readBytes} の誤りのとき、UTF-8 として読めないバイトがあるとき（最初の位置の行つき）
     */
    public static String readUtf8(Path path, String item) {
        byte[] bytes = withoutBom(readBytes(path, item));
        CharsetDecoder decoder = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer in = ByteBuffer.wrap(bytes);
        CharBuffer out = CharBuffer.allocate(bytes.length);
        CoderResult result = decoder.decode(in, out, true);
        if (result.isError()) {
            throw new FsaInputException(
                    path, lineAt(bytes, in.position()), item, "UTF-8 として読めないバイトがあります。", "ファイルを UTF-8 で保存し直してください。");
        }
        result = decoder.flush(out);
        if (result.isError()) {
            throw new FsaInputException(
                    path, lineAt(bytes, bytes.length), item, "UTF-8 として読めないバイトがあります。", "ファイルを UTF-8 で保存し直してください。");
        }
        out.flip();
        return out.toString();
    }

    /**
     * 大きさの上限つきで読み、UTF-8 として読めないバイトは置き換えて読む（settings.gradle(.kts)。先頭の BOM は読み飛ばす）。
     *
     * <p>置き換えたときは、呼び出した側が警告を作る。
     *
     * @param path ファイル
     * @param item 誤りの表示に使う項目の名前
     * @return 本文と、置き換えたか
     * @throws FsaInputException {@link #readBytes} の誤りのとき
     */
    public static Decoded readUtf8Lenient(Path path, String item) {
        byte[] bytes = withoutBom(readBytes(path, item));
        CharsetDecoder strict = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try {
            return new Decoded(strict.decode(ByteBuffer.wrap(bytes)).toString(), false);
        } catch (CharacterCodingException e) {
            CharsetDecoder lenient = StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE);
            try {
                return new Decoded(lenient.decode(ByteBuffer.wrap(bytes)).toString(), true);
            } catch (CharacterCodingException impossible) {
                throw new FsaInternalException("decoding with REPLACE must not fail", impossible);
            }
        }
    }

    private static byte[] withoutBom(byte[] bytes) {
        if (bytes.length >= BOM.length && bytes[0] == BOM[0] && bytes[1] == BOM[1] && bytes[2] == BOM[2]) {
            byte[] rest = new byte[bytes.length - BOM.length];
            System.arraycopy(bytes, BOM.length, rest, 0, rest.length);
            return rest;
        }
        return bytes;
    }

    /** バイトの位置を含む行（1 から）。 */
    private static int lineAt(byte[] bytes, int position) {
        int line = 1;
        for (int i = 0; i < position && i < bytes.length; i++) {
            if (bytes[i] == '\n') {
                line++;
            }
        }
        return line;
    }

    private static FsaInputException unreadable(Path path, String item, IOException e) {
        return new FsaInputException(
                path,
                null,
                item,
                "ファイルを読めません（" + e.getClass().getSimpleName() + "）。",
                "ファイルの読み取りの権限を確かめてください（" + item + "）。",
                e);
    }
}
