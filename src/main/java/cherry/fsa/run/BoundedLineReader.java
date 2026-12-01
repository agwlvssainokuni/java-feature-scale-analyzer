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
package cherry.fsa.run;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 上限つきで1行ずつ取り出す（NFR10.9、security-design.md 4）。{@code BufferedReader.readLine} は1行の長さに上限がないため使わない。
 *
 * <p>{@link InputStream} から 64 KB ずつ読み、LF までを1行にする。行の終わりの CR は除く。1行が上限のバイト数を超えた時点で、改行を待たずに読むのをやめる。ファイル全体の大きさには上限を設けない。
 */
final class BoundedLineReader {

    /** 1行の上限（1 MB）。 */
    static final int MAX_LINE_BYTES = 1024 * 1024;

    private static final int BUFFER_BYTES = 64 * 1024;

    /** 1行が上限を超えた。 */
    static final class LineTooLongException extends Exception {
        private static final long serialVersionUID = 1L;

        private final int lineNumber;

        LineTooLongException(int lineNumber) {
            super("line " + lineNumber + " is longer than the limit");
            this.lineNumber = lineNumber;
        }

        /**
         * 上限を超えた行。
         *
         * @return 行番号（1 から）
         */
        int lineNumber() {
            return lineNumber;
        }
    }

    private final InputStream in;
    private final int maxLineBytes;
    private final byte[] buffer = new byte[BUFFER_BYTES];
    private int position;
    private int limit;
    private int lineNumber;
    private boolean eof;

    BoundedLineReader(InputStream in, int maxLineBytes) {
        this.in = Objects.requireNonNull(in, "in");
        if (maxLineBytes < 1) {
            throw new IllegalArgumentException("maxLineBytes must be positive: " + maxLineBytes);
        }
        this.maxLineBytes = maxLineBytes;
    }

    /**
     * 次の行を読む。
     *
     * @return 行のバイト列（LF と、その前の CR を除く）。終わりなら null
     * @throws IOException 読めないとき
     * @throws LineTooLongException 1行が上限を超えたとき
     */
    byte @Nullable [] next() throws IOException, LineTooLongException {
        if (eof && position >= limit) {
            return null;
        }
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        int length = 0;
        while (true) {
            if (position >= limit) {
                limit = in.read(buffer);
                position = 0;
                if (limit <= 0) {
                    limit = 0;
                    eof = true;
                    if (length == 0) {
                        return null;
                    }
                    lineNumber++;
                    byte[] last = stripCr(line.toByteArray());
                    if (last.length > maxLineBytes) {
                        throw new LineTooLongException(lineNumber);
                    }
                    return last;
                }
            }
            int start = position;
            while (position < limit && buffer[position] != '\n') {
                position++;
            }
            int chunk = position - start;
            if (length + chunk > maxLineBytes + 1) {
                // 行の終わりの CR の分だけ 1 バイトの余裕を見て、それを超えたら改行を待たずにやめる
                throw new LineTooLongException(lineNumber + 1);
            }
            line.write(buffer, start, chunk);
            length += chunk;
            if (position < limit) {
                position++; // LF を飛ばす
                lineNumber++;
                byte[] bytes = stripCr(line.toByteArray());
                if (bytes.length > maxLineBytes) {
                    throw new LineTooLongException(lineNumber);
                }
                return bytes;
            }
        }
    }

    /**
     * 最後に読んだ行の番号。
     *
     * @return 行番号（1 から。まだ読んでいなければ 0）
     */
    int lineNumber() {
        return lineNumber;
    }

    private static byte[] stripCr(byte[] bytes) {
        if (bytes.length > 0 && bytes[bytes.length - 1] == '\r') {
            byte[] trimmed = new byte[bytes.length - 1];
            System.arraycopy(bytes, 0, trimmed, 0, trimmed.length);
            return trimmed;
        }
        return bytes;
    }
}
