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

import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.scan.SourceFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 状態機械による行の分類（functional-spec.md ST1）。
 *
 * <p>状態は「通常」「ブロックコメントの中」「文字列の中」。改行は LF と CRLF の両方で行を区切る。テキストブロック・文字リテラル・BOM などの境界は u2 で仕上げる。
 */
final class StateMachineLineClassifier implements LineClassifier {

    private enum State {
        NORMAL,
        BLOCK_COMMENT,
        IN_STRING
    }

    @Override
    public FileLineProfile classify(SourceFile file, byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        List<String> lines = splitLines(text);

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
                        } else if (c == '"') {
                            hasCode = true;
                            state = State.IN_STRING;
                        } else if (!Character.isWhitespace(c)) {
                            hasCode = true;
                        }
                    }
                    case BLOCK_COMMENT -> {
                        if (c == '*' && next == '/') {
                            hasComment = true;
                            state = State.NORMAL;
                            i += 2;
                            continue;
                        } else if (!Character.isWhitespace(c)) {
                            hasComment = true;
                        }
                    }
                    case IN_STRING -> {
                        hasCode = true;
                        if (c == '\\') {
                            i += 2;
                            continue;
                        } else if (c == '"') {
                            state = State.NORMAL;
                        }
                    }
                }
                i++;
            }
            if (state == State.IN_STRING) {
                // 閉じていない文字列は行末で終える（テキストブロックは u2）
                state = State.NORMAL;
            }
            LineClass lineClass = hasCode ? LineClass.CODE : hasComment ? LineClass.COMMENT : LineClass.BLANK;
            classes.add(lineClass);
            totals = totals.plus(LineCounts.of(lineClass));
        }

        // BR3.2：code + comment + blank は物理行数と等しい
        long physicalLines = countPhysicalLines(text);
        if (totals.total() != physicalLines || classes.size() != physicalLines) {
            throw new FsaInternalException("line classification does not match the physical line count: "
                    + file.relativePath() + " (" + totals.total() + " != " + physicalLines + ")");
        }
        return new FileLineProfile(file.relativePath(), classes, totals, List.of());
    }

    /** LF と CRLF で区切る。最終行に改行がなくても1行。空の内容は 0 行。 */
    private static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                int end = i > start && text.charAt(i - 1) == '\r' ? i - 1 : i;
                lines.add(text.substring(start, end));
                start = i + 1;
            }
        }
        if (start < text.length()) {
            lines.add(text.substring(start));
        }
        return lines;
    }

    private static long countPhysicalLines(String text) {
        if (text.isEmpty()) {
            return 0;
        }
        long newlines = text.chars().filter(c -> c == '\n').count();
        return text.endsWith("\n") ? newlines : newlines + 1;
    }
}
