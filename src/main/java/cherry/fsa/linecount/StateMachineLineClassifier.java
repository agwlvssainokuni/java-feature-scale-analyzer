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
package cherry.fsa.linecount;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.linecount.FileLineProfile.LineTerminator;
import cherry.fsa.scan.SourceFile;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 状態機械による行の分類（functional-spec.md ST1、BR1.1〜BR1.6）。
 *
 * <p>状態は「通常」「ブロックコメントの中」「文字列の中」「文字リテラルの中」「テキストブロックの中」の5つ。改行は LF・CRLF・CR のどれでも1行の終わりとし、先頭の UTF-8 の BOM は読み飛ばす。UTF-8 として読めないバイトは U+FFFD に置き換えて続ける。
 */
final class StateMachineLineClassifier implements LineClassifier {

    private static final byte LF = '\n';
    private static final byte CR = '\r';

    private enum State {
        NORMAL,
        BLOCK_COMMENT,
        IN_STRING,
        IN_CHAR,
        TEXT_BLOCK
    }

    /** UTF-8 として読んだ結果。firstInvalidOffset は最初の読めないバイトの位置（なければ -1）。 */
    private record Decoded(String text, int firstInvalidOffset) {}

    @Override
    public FileLineProfile classify(SourceFile file, byte[] content) {
        // BR1.4：先頭の BOM は行の中身に数えない
        boolean hasBom = content.length >= 3
                && content[0] == (byte) 0xEF
                && content[1] == (byte) 0xBB
                && content[2] == (byte) 0xBF;
        int start = hasBom ? 3 : 0;

        // BR1.6：読めないバイトは置き換えて続ける（行の区切りはバイトの LF・CR で決まるので行数は変わらない）
        Decoded decoded = decode(content, start);
        List<Diagnostic> diagnostics = new ArrayList<>();
        if (decoded.firstInvalidOffset() >= 0) {
            int line = 1 + countTerminators(content, start, decoded.firstInvalidOffset());
            diagnostics.add(Diagnostic.warning(
                    DiagnosticKind.ENCODING_INVALID,
                    file.relativePath(),
                    line,
                    "invalid UTF-8 byte sequence replaced with U+FFFD"));
        }

        String text = decoded.text();
        Set<LineTerminator> terminators = EnumSet.noneOf(LineTerminator.class);
        List<String> lines = splitLines(text, terminators);

        List<LineClass> classes = new ArrayList<>(lines.size());
        LineCounts totals = LineCounts.ZERO;
        State state = State.NORMAL;
        for (String line : lines) {
            boolean hasCode = false;
            boolean hasComment = false;
            int i = 0;
            while (i < line.length()) {
                char c = line.charAt(i);
                char next = i + 1 < line.length() ? line.charAt(i + 1) : '\0';
                switch (state) {
                    case NORMAL -> {
                        if (c == '/' && next == '/') {
                            hasComment = true;
                            i = line.length();
                            continue;
                        } else if (c == '/' && next == '*') {
                            hasComment = true;
                            state = State.BLOCK_COMMENT;
                            i += 2;
                            continue;
                        } else if (c == '"' && opensTextBlock(line, i)) {
                            hasCode = true;
                            state = State.TEXT_BLOCK;
                            i = line.length();
                            continue;
                        } else if (c == '"') {
                            hasCode = true;
                            state = State.IN_STRING;
                        } else if (c == '\'') {
                            hasCode = true;
                            state = State.IN_CHAR;
                        } else if (!isWhitespace(c)) {
                            hasCode = true;
                        }
                    }
                    case BLOCK_COMMENT -> {
                        if (c == '*' && next == '/') {
                            hasComment = true;
                            state = State.NORMAL;
                            i += 2;
                            continue;
                        } else if (!isWhitespace(c)) {
                            hasComment = true;
                        }
                    }
                    case IN_STRING, IN_CHAR -> {
                        hasCode = true;
                        char close = state == State.IN_STRING ? '"' : '\'';
                        if (c == '\\') {
                            i += 2;
                            continue;
                        } else if (c == close) {
                            state = State.NORMAL;
                        }
                    }
                    case TEXT_BLOCK -> {
                        if (c == '\\') {
                            hasCode = true;
                            i += 2;
                            continue;
                        } else if (line.startsWith("\"\"\"", i)) {
                            hasCode = true;
                            state = State.NORMAL;
                            i += 3;
                            continue;
                        } else if (!isWhitespace(c)) {
                            // BR1.3：テキストブロックの中は、空白だけの行を除いて CODE
                            hasCode = true;
                        }
                    }
                }
                i++;
            }
            if (state == State.IN_STRING || state == State.IN_CHAR) {
                // BR1.2：閉じていない文字列・文字リテラルは行末で終える（構文の誤りは構文解析に任せる）
                state = State.NORMAL;
            }
            LineClass lineClass = hasCode ? LineClass.CODE : hasComment ? LineClass.COMMENT : LineClass.BLANK;
            classes.add(lineClass);
            totals = totals.plus(LineCounts.of(lineClass));
        }

        // BR1.5：code + comment + blank は物理行数（バイトの改行から数える）と等しい
        long physicalLines = countPhysicalLines(content, start);
        if (totals.total() != physicalLines || classes.size() != physicalLines) {
            throw new FsaInternalException("line classification does not match the physical line count: "
                    + file.relativePath() + " (" + totals.total() + " != " + physicalLines + ")");
        }
        return new FileLineProfile(file.relativePath(), classes, totals, hasBom, terminators, text, diagnostics, null);
    }

    /** {@code """} の後ろが行末まで空白だけなら、テキストブロックの始まり。 */
    private static boolean opensTextBlock(String line, int index) {
        if (!line.startsWith("\"\"\"", index)) {
            return false;
        }
        for (int i = index + 3; i < line.length(); i++) {
            if (!isWhitespace(line.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /** BR1.4：空白・タブ・改ページと、Unicode の空白文字。 */
    private static boolean isWhitespace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    /** UTF-8 として読み、読めないバイトは U+FFFD に置き換える。 */
    private static Decoded decode(byte[] content, int start) {
        CharsetDecoder decoder = StandardCharsets.UTF_8
                .newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        ByteBuffer in = ByteBuffer.wrap(content, start, content.length - start);
        // UTF-8 では、1 バイトから 1 文字より多くはならない（4 バイトの文字が 2 文字になる）
        CharBuffer out = CharBuffer.allocate(content.length - start + 1);
        int firstInvalid = -1;
        while (true) {
            CoderResult result = decoder.decode(in, out, true);
            if (result.isError()) {
                if (firstInvalid < 0) {
                    firstInvalid = in.position();
                }
                out.put('�');
                in.position(in.position() + result.length());
            } else if (result.isUnderflow()) {
                break;
            } else {
                throw new FsaInternalException("decode buffer overflow: " + result);
            }
        }
        CoderResult flushed = decoder.flush(out);
        if (!flushed.isUnderflow()) {
            throw new FsaInternalException("decode flush failed: " + flushed);
        }
        out.flip();
        return new Decoded(out.toString(), firstInvalid);
    }

    /** LF・CRLF・CR で区切る。最終行に改行がなくても1行。空の内容は 0 行。 */
    private static List<String> splitLines(String text, Set<LineTerminator> terminators) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\n') {
                lines.add(text.substring(start, i));
                terminators.add(LineTerminator.LF);
                start = i + 1;
            } else if (c == '\r') {
                lines.add(text.substring(start, i));
                if (i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    terminators.add(LineTerminator.CRLF);
                    i++;
                } else {
                    terminators.add(LineTerminator.CR);
                }
                start = i + 1;
            }
            i++;
        }
        if (start < text.length()) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    /** バイトの範囲の中の改行の数（CRLF は1つ）。 */
    private static int countTerminators(byte[] content, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) {
            if (content[i] == LF) {
                count++;
            } else if (content[i] == CR && (i + 1 >= content.length || content[i + 1] != LF)) {
                count++;
            }
        }
        return count;
    }

    /** BR1.5：物理行数 = 改行の数。最後の改行の後に文字があれば1行足す。 */
    private static long countPhysicalLines(byte[] content, int start) {
        if (content.length <= start) {
            return 0;
        }
        long lines = countTerminators(content, start, content.length);
        byte last = content[content.length - 1];
        return last == LF || last == CR ? lines : lines + 1;
    }
}
