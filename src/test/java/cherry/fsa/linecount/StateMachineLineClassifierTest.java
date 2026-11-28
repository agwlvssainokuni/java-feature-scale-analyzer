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

import cherry.fsa.core.LineCounts;
import cherry.fsa.scan.SourceFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
    }
}
