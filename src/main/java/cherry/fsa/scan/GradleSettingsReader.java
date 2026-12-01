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

import cherry.fsa.core.InputText;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * settings.gradle(.kts) の {@code include} に文字列で書かれた値を拾う（BR1.3、functional-spec.md ST1、NFR10.5）。
 *
 * <p>Gradle は実行せず、スクリプトとしても実行しない。コメント（{@code //} と、スラッシュとアスタリスクで囲むブロックのコメント）と文字列（{@code '...'}・{@code "..."}・三重の引用符、{@code \}
 * のエスケープ）を見分ける自前の字句の読み取りで、{@code include(...)} と {@code include '...'} の引数のうち、{@code $} を含まない文字列だけを拾う。括弧のない呼び出しは行の終わりかセミコロンで終わる（{@code
 * include 'a'; include 'b'}）。文字列でない引数（変数・関数の呼び出し・ループ）、{@code projectDir} の付け替え、{@code includeBuild}、{@code includeFlat}、{@code $}
 * を含む文字列、読めないバイトがあれば、拾えないものがあったことを返す。
 */
final class GradleSettingsReader {

    /**
     * 読んだ結果。
     *
     * @param modulePaths モジュールのディレクトリ（対象ルートからの相対、{@code /} 区切り。途中のプロジェクトを含む。見つけた順）
     * @param incomplete 拾えない書き方があったか
     * @param incompleteLine 最初の拾えない書き方の行（なければ null）
     */
    record Result(
            List<String> modulePaths,
            boolean incomplete,
            @Nullable Integer incompleteLine) {
        Result {
            modulePaths = List.copyOf(modulePaths);
        }
    }

    private enum Kind {
        IDENTIFIER,
        STRING,
        SYMBOL,
        NEWLINE
    }

    private record Token(Kind kind, String text, int line) {
        boolean is(Kind expectedKind, String expectedText) {
            return kind == expectedKind && text.equals(expectedText);
        }
    }

    private GradleSettingsReader() {}

    /**
     * settings.gradle(.kts) を読む。
     *
     * @param settings ファイル
     * @param relativePath 対象ルートからの相対パス（誤りの表示に使う）
     * @return 拾ったモジュールと、拾えないものがあったか
     * @throws cherry.fsa.core.FsaInputException ファイルが読めない・大きすぎるとき
     */
    static Result read(Path settings, String relativePath) {
        InputText.Decoded decoded = InputText.readUtf8Lenient(settings, relativePath);
        Parser parser = new Parser(tokenize(decoded.text()));
        parser.parse();
        if (decoded.replaced()) {
            parser.markIncomplete(1);
        }
        return new Result(List.copyOf(parser.modulePaths), parser.incompleteLine != null, parser.incompleteLine);
    }

    /** 本文を字句に分ける。コメントは捨て、改行は残す（Groovy の括弧のない呼び出しの終わりを知るため）。 */
    private static List<Token> tokenize(String text) {
        List<Token> tokens = new ArrayList<>();
        int line = 1;
        int i = 0;
        int length = text.length();
        while (i < length) {
            char c = text.charAt(i);
            if (c == '\n') {
                tokens.add(new Token(Kind.NEWLINE, "\n", line));
                line++;
                i++;
            } else if (Character.isWhitespace(c)) {
                i++;
            } else if (text.startsWith("//", i)) {
                while (i < length && text.charAt(i) != '\n') {
                    i++;
                }
            } else if (text.startsWith("/*", i)) {
                int end = text.indexOf("*/", i + 2);
                int stop = end < 0 ? length : end + 2;
                line += count(text, i, stop);
                i = stop;
            } else if (c == '"' || c == '\'') {
                int start = i;
                int startLine = line;
                String quote = text.startsWith(String.valueOf(c).repeat(3), i)
                        ? String.valueOf(c).repeat(3)
                        : String.valueOf(c);
                i += quote.length();
                StringBuilder value = new StringBuilder();
                while (i < length && !text.startsWith(quote, i)) {
                    char d = text.charAt(i);
                    if (d == '\\' && i + 1 < length) {
                        value.append(text.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    if (d == '\n' && quote.length() == 1) {
                        break;
                    }
                    value.append(d);
                    i++;
                }
                i = Math.min(length, i + quote.length());
                line += count(text, start, i);
                tokens.add(new Token(Kind.STRING, value.toString(), startLine));
            } else if (Character.isJavaIdentifierStart(c)) {
                int start = i;
                while (i < length && Character.isJavaIdentifierPart(text.charAt(i))) {
                    i++;
                }
                tokens.add(new Token(Kind.IDENTIFIER, text.substring(start, i), line));
            } else {
                tokens.add(new Token(Kind.SYMBOL, String.valueOf(c), line));
                i++;
            }
        }
        return tokens;
    }

    private static int count(String text, int from, int to) {
        int n = 0;
        for (int i = from; i < to && i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    /** 字句の並びから include の文字列を拾う。 */
    private static final class Parser {

        private final List<Token> tokens;
        private final Set<String> modulePaths = new LinkedHashSet<>();
        private @Nullable Integer incompleteLine;
        private int position;

        Parser(List<Token> tokens) {
            this.tokens = tokens;
        }

        void parse() {
            while (position < tokens.size()) {
                Token token = tokens.get(position++);
                if (token.kind() != Kind.IDENTIFIER) {
                    continue;
                }
                switch (token.text()) {
                    case "include" -> parseInclude(token);
                    // includeFlat は対象ルートの外（隣のディレクトリ）を指すので拾わず、拾えない書き方として警告にする
                    case "includeBuild", "includeFlat", "projectDir" -> markIncomplete(token.line());
                    default -> {
                        // ほかの語は読まない
                    }
                }
            }
        }

        private void parseInclude(Token include) {
            if (position < tokens.size() && tokens.get(position).is(Kind.SYMBOL, "(")) {
                position++;
                parseArguments(include.line(), true);
            } else {
                parseArguments(include.line(), false);
            }
        }

        /** 引数を読む。括弧の中は改行をまたぎ、括弧のない呼び出しは、カンマで終わらない行の終わりまで。 */
        private void parseArguments(int line, boolean parenthesized) {
            List<Token> argument = new ArrayList<>();
            int depth = 0;
            int count = 0;
            boolean afterComma = false;
            while (position < tokens.size()) {
                Token token = tokens.get(position);
                position++;
                if (token.kind() == Kind.NEWLINE) {
                    if (parenthesized || depth > 0 || afterComma) {
                        continue;
                    }
                    break;
                }
                if (parenthesized && depth == 0 && token.is(Kind.SYMBOL, ")")) {
                    break;
                }
                if (!parenthesized && depth == 0 && token.is(Kind.SYMBOL, ";")) {
                    // セミコロンで区切った次の文（include 'a'; include 'b'）は、次の呼び出しとして読む
                    position--;
                    break;
                }
                afterComma = false;
                if (isOpen(token)) {
                    depth++;
                } else if (isClose(token)) {
                    depth = Math.max(0, depth - 1);
                }
                if (depth == 0 && token.is(Kind.SYMBOL, ",")) {
                    count += finishArgument(argument);
                    argument.clear();
                    afterComma = true;
                    continue;
                }
                argument.add(token);
            }
            count += finishArgument(argument);
            if (count == 0) {
                markIncomplete(line);
            }
        }

        private static boolean isOpen(Token token) {
            return token.is(Kind.SYMBOL, "(") || token.is(Kind.SYMBOL, "[") || token.is(Kind.SYMBOL, "{");
        }

        private static boolean isClose(Token token) {
            return token.is(Kind.SYMBOL, ")") || token.is(Kind.SYMBOL, "]") || token.is(Kind.SYMBOL, "}");
        }

        /** 1つの引数を確かめ、文字列なら拾う。文字列でなければ拾えないものとして記録する。引数があれば 1。 */
        private int finishArgument(List<Token> argument) {
            if (argument.isEmpty()) {
                return 0;
            }
            Token first = argument.getFirst();
            if (argument.size() == 1
                    && first.kind() == Kind.STRING
                    && first.text().indexOf('$') < 0) {
                addModule(first);
            } else {
                markIncomplete(first.line());
            }
            return 1;
        }

        private void addModule(Token token) {
            String value = token.text();
            String trimmed = value.startsWith(":") ? value.substring(1) : value;
            if (trimmed.isEmpty()) {
                markIncomplete(token.line());
                return;
            }
            StringBuilder path = new StringBuilder();
            for (String segment : trimmed.split(":", -1)) {
                if (segment.isEmpty()) {
                    markIncomplete(token.line());
                    return;
                }
                if (!path.isEmpty()) {
                    path.append('/');
                }
                path.append(segment);
                modulePaths.add(path.toString());
            }
        }

        void markIncomplete(int line) {
            if (incompleteLine == null || line < incompleteLine) {
                incompleteLine = line;
            }
        }
    }
}
