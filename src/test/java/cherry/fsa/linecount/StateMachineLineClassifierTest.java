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

import static cherry.fsa.core.LineClass.BLANK;
import static cherry.fsa.core.LineClass.CODE;
import static cherry.fsa.core.LineClass.COMMENT;
import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.LineCounts;
import cherry.fsa.linecount.FileLineProfile.LineTerminator;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.testing.ByteFixtures;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

class StateMachineLineClassifierTest {

    private final LineClassifier classifier = new StateMachineLineClassifier();
    private final SourceFile file = new SourceFile("a/A.java", ".", false, Path.of("a", "A.java"));

    private FileLineProfile classify(String content) {
        return classifier.classify(file, content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void slashesInsideStringAreCode() {
        assertThat(classify("String url = \"http://example\";\n").lineClasses()).containsExactly(CODE);
        assertThat(classify("String s = \"/* not a comment */\";\n").lineClasses())
                .containsExactly(CODE);
    }

    @Test
    void codeWithTrailingCommentIsCode() {
        assertThat(classify("int x = 1; // count\n").lineClasses()).containsExactly(CODE);
        assertThat(classify("/* lead */ int y;\n").lineClasses()).containsExactly(CODE);
    }

    @Test
    void unclosedBlockCommentContinuesAsComment() {
        FileLineProfile profile = classify("/*\n * text\n\n */\nint z;\n");

        assertThat(profile.lineClasses()).containsExactly(COMMENT, COMMENT, BLANK, COMMENT, CODE);
        assertThat(profile.totals()).isEqualTo(new LineCounts(1, 3, 1));
    }

    @Test
    void whitespaceOnlyIsBlank() {
        assertThat(classify("   \n\t\n").lineClasses()).containsExactly(BLANK, BLANK);
    }

    @Test
    void escapedQuoteStaysInsideString() {
        FileLineProfile profile = classify("String s = \"a\\\" // still string\";\n// comment\n");

        assertThat(profile.lineClasses()).containsExactly(CODE, COMMENT);
    }

    @Test
    void totalsEqualPhysicalLinesWithOrWithoutFinalNewline() {
        assertThat(classify("a();\nb();").totals().total()).isEqualTo(2);
        assertThat(classify("a();\nb();\n").totals().total()).isEqualTo(2);
        assertThat(classify("a();\n\n").lineClasses()).containsExactly(CODE, BLANK);
    }

    @Test
    void crlfSeparatesLinesLikeLf() {
        FileLineProfile crlf = classify("int a;\r\n// c\r\n\r\nint b;");
        FileLineProfile lf = classify("int a;\n// c\n\nint b;");

        assertThat(crlf.lineClasses()).containsExactly(CODE, COMMENT, BLANK, CODE);
        assertThat(crlf.lineClasses()).isEqualTo(lf.lineClasses());
    }

    @Test
    void emptyFileHasZeroLines() {
        FileLineProfile profile = classify("");

        assertThat(profile.lineClasses()).isEmpty();
        assertThat(profile.totals()).isEqualTo(LineCounts.ZERO);
        assertThat(profile.relativePath()).isEqualTo("a/A.java");
        assertThat(profile.lineTerminators()).isEmpty();
        assertThat(profile.decodedText()).isEmpty();
    }

    @Test
    void textBlockBlankLinesAreBlankAndSymbolsInsideAreCode() {
        // BR1.2・BR1.3：テキストブロックの中の空白だけの行は BLANK、// や " や /* はコード
        FileLineProfile profile = classify("""
                String q = \"""
                    a // not a comment

                    "b" /* not a comment */
                   \s
                    \""";
                // after
                """);

        assertThat(profile.lineClasses()).containsExactly(CODE, CODE, BLANK, CODE, BLANK, CODE, COMMENT);
        assertThat(profile.totals()).isEqualTo(new LineCounts(4, 1, 2));
    }

    @Test
    void escapedQuotesDoNotCloseTextBlock() {
        FileLineProfile profile = classify("String q = \"\"\"\n    \\\"\"\" still inside\n    \"\"\";\n// c\n");

        assertThat(profile.lineClasses()).containsExactly(CODE, CODE, CODE, COMMENT);
    }

    @Test
    void charLiteralsDoNotStartStrings() {
        // BR1.2：'"'・'\''・'/' は文字リテラルで、文字列やコメントの状態に入らない
        FileLineProfile profile =
                classify("char a = '\"';\n// c1\nchar b = '\\'';\n// c2\nchar s = '/'; char t = '/';\n// c3\n");

        assertThat(profile.lineClasses()).containsExactly(CODE, COMMENT, CODE, COMMENT, CODE, COMMENT);
    }

    @Test
    void unclosedStringOrCharEndsAtLineEnd() {
        FileLineProfile profile = classify("String s = \"abc\n// c\nchar x = 'a\n// d\n");

        assertThat(profile.lineClasses()).containsExactly(CODE, COMMENT, CODE, COMMENT);
    }

    @Test
    void blockCommentOpenerInsideStringIsCode() {
        FileLineProfile profile = classify("String s = \"/*\";\nint x;\n");

        assertThat(profile.lineClasses()).containsExactly(CODE, CODE);
    }

    @Test
    void crCrlfAndMixedTerminatorsGiveTheSameResultAsLf() {
        FileLineProfile lf = classifier.classify(file, ByteFixtures.lf(ByteFixtures.SAMPLE));
        FileLineProfile crlf = classifier.classify(file, ByteFixtures.crlf(ByteFixtures.SAMPLE));
        FileLineProfile cr = classifier.classify(file, ByteFixtures.cr(ByteFixtures.SAMPLE));
        FileLineProfile mixed = classifier.classify(file, ByteFixtures.mixed(ByteFixtures.SAMPLE));

        assertThat(lf.totals()).isEqualTo(new LineCounts(7, 5, 1));
        assertThat(lf.lineTerminators()).containsExactly(LineTerminator.LF);
        for (FileLineProfile other : List.of(crlf, cr, mixed)) {
            assertThat(other.lineClasses()).isEqualTo(lf.lineClasses());
            assertThat(other.totals()).isEqualTo(lf.totals());
            assertThat(other.diagnostics()).isEmpty();
        }
        assertThat(crlf.lineTerminators()).containsExactly(LineTerminator.CRLF);
        assertThat(cr.lineTerminators()).containsExactly(LineTerminator.CR);
        assertThat(mixed.lineTerminators()).containsExactly(LineTerminator.LF, LineTerminator.CRLF, LineTerminator.CR);
        // 構文解析に渡す本文は改行をそのまま持つ（行番号がずれない）
        assertThat(crlf.decodedText()).isEqualTo(ByteFixtures.SAMPLE.replace("\n", "\r\n"));
    }

    @Test
    void bomIsSkippedAndGivesTheSameResultAsWithoutBom() {
        FileLineProfile plain = classifier.classify(file, ByteFixtures.lf(ByteFixtures.SAMPLE));
        FileLineProfile bom = classifier.classify(file, ByteFixtures.withBom(ByteFixtures.lf(ByteFixtures.SAMPLE)));

        assertThat(bom.hasBom()).isTrue();
        assertThat(plain.hasBom()).isFalse();
        assertThat(bom.lineClasses()).isEqualTo(plain.lineClasses());
        assertThat(bom.decodedText()).isEqualTo(ByteFixtures.SAMPLE);
        // BOM だけの行は空行（BOM は行の中身に数えない）
        assertThat(classifier
                        .classify(file, ByteFixtures.withBom(ByteFixtures.lf("\nint x;\n")))
                        .lineClasses())
                .containsExactly(BLANK, CODE);
    }

    @Test
    void invalidUtf8IsReplacedWithOneDiagnosticAndTheSameLineCount() {
        FileLineProfile profile = classifier.classify(file, ByteFixtures.shiftJisComment());

        assertThat(profile.lineClasses()).containsExactly(CODE, CODE, COMMENT, CODE, CODE);
        assertThat(profile.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.ENCODING_INVALID);
            assertThat(d.relativePath()).isEqualTo("a/A.java");
            assertThat(d.line()).isEqualTo(3);
        });
        assertThat(profile.decodedText()).contains("\uFFFD").startsWith("package fixture.generated;\n");
        // 行の途中で切れた UTF-8 の並びも置き換える
        byte[] truncated = {'a', '\n', (byte) 0xE3, (byte) 0x81};
        FileLineProfile cut = classifier.classify(file, truncated);
        assertThat(cut.lineClasses()).containsExactly(CODE, CODE);
        assertThat(cut.diagnostics())
                .singleElement()
                .satisfies(d -> assertThat(d.line()).isEqualTo(2));
    }

    @Test
    void totalsEqualPhysicalLinesForTerminatorEdgeCases() {
        assertThat(classifier.classify(file, new byte[] {'\r'}).lineClasses()).containsExactly(BLANK);
        assertThat(classifier
                        .classify(file, new byte[] {'a', '\r', '\r', '\n', 'b'})
                        .lineClasses())
                .containsExactly(CODE, BLANK, CODE);
        assertThat(classify("x;\n\n\n").totals()).isEqualTo(new LineCounts(1, 0, 2));
    }

    @Test
    void unicodeSpaceOnlyLineIsBlank() {
        assertThat(classify("\u00A0\u3000\f\n int a;\n").lineClasses()).containsExactly(BLANK, CODE);
    }

    @Test
    void textBlockFixtureMatchesTheRules() throws IOException {
        byte[] content;
        try (InputStream in =
                StateMachineLineClassifierTest.class.getResourceAsStream("/fixtures/measurement/TextBlock.java")) {
            content = Objects.requireNonNull(in).readAllBytes();
        }
        FileLineProfile profile = classifier.classify(file, content);

        // ヘッダー 15 行・package・空行・class・テキストブロック 6 行（うち空行 1）・閉じ括弧
        assertThat(profile.totals()).isEqualTo(new LineCounts(8, 15, 2));
    }
}
