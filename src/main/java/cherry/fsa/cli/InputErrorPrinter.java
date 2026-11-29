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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import java.io.PrintWriter;

/**
 * 入力の誤りを標準エラーに書く（BR6.1、FR1.6、C7）。
 *
 * <p>1件ごとに、何が（理由）・どこで（ファイルと行）・どの項目か・どう直すかを書く。表示は最大 20 件で、超えた分は「ほかに N 件」と書く。ファイルのパス・項目・理由・直し方は利用者の入力（ディレクトリ名など）から来ることがあるので、すべて
 * {@link DisplayText#quote(String)} を通す（NFR10.7）。
 */
final class InputErrorPrinter {

    private InputErrorPrinter() {}

    /**
     * 入力の誤りを書く。
     *
     * @param error 入力の誤り
     * @param messages 文言
     * @param language 言語
     * @param err 標準エラー
     */
    static void print(FsaInputException error, Messages messages, Language language, PrintWriter err) {
        for (InputProblem problem : error.problems()) {
            // 項目・理由・直し方も、ディレクトリ名や設定の値から来ることがあるので、表示の前に加工する（u4 のコードのレビューの申し送り、NFR10.7）
            err.println(messages.text(MessageKey.ERROR_INPUT, language, DisplayText.quote(problem.reason())));
            if (problem.file() != null) {
                err.println(messages.text(
                        MessageKey.ERROR_INPUT_FILE,
                        language,
                        DisplayText.quote(problem.file().toString())));
            }
            if (problem.line() != null) {
                err.println(messages.text(MessageKey.ERROR_INPUT_LINE, language, problem.line()));
            }
            if (problem.item() != null) {
                err.println(messages.text(MessageKey.ERROR_INPUT_ITEM, language, DisplayText.quote(problem.item())));
            }
            err.println(messages.text(MessageKey.ERROR_INPUT_FIX, language, DisplayText.quote(problem.fix())));
        }
        if (error.omittedCount() > 0) {
            err.println(messages.text(MessageKey.ERROR_INPUT_OMITTED, language, error.omittedCount()));
        }
        err.flush();
    }
}
