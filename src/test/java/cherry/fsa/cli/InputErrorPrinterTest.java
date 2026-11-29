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
package cherry.fsa.cli;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 入力の誤りの表示（入力の読み込みのコードのレビューの申し送り、NFR10.7）。 */
class InputErrorPrinterTest {

    private static final String ESC = String.valueOf((char) 0x1b);
    private static final String BEL = String.valueOf((char) 0x07);
    private static final String LINE_SEPARATOR = String.valueOf((char) 0x2028);

    private static String print(InputProblem problem) {
        StringWriter err = new StringWriter();
        InputErrorPrinter.print(
                FsaInputException.of(List.of(problem)), Messages.create(), Language.JA, new PrintWriter(err));
        return err.toString();
    }

    @Test
    void itemReasonAndFixAreQuotedBeforeDisplay() {
        // ディレクトリ名から来た値に端末の制御文字（ESC・BEL）や行の区切りが入っていても、そのまま端末に出さない
        String output = print(new InputProblem(
                Path.of("conf.yaml"),
                3,
                "modules" + ESC + "[2J",
                "モジュール「web" + ESC + "]0;x" + BEL + "」がありません。",
                "名前を" + LINE_SEPARATOR + "確かめてください。"));

        assertThat(output)
                .doesNotContain(ESC)
                .doesNotContain(BEL)
                .doesNotContain(LINE_SEPARATOR)
                .contains("modules\\u001B[2J")
                .contains("web\\u001B]0;x\\u0007")
                .contains("名前を\\u2028確かめてください。");
    }

    @Test
    void ordinaryValuesAreShownAsTheyAre() {
        String output = print(new InputProblem(null, null, "--classpath", "依存 JAR がありません。", "指定してください。"));

        assertThat(output).contains("--classpath").contains("依存 JAR がありません。").contains("指定してください。");
    }

    @Test
    void longValuesAreCut() {
        String output = print(new InputProblem(null, null, null, "あ".repeat(300), "直してください。"));

        assertThat(output).contains("あ".repeat(200) + "…").doesNotContain("あ".repeat(201));
    }
}
