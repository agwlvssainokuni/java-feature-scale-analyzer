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

import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 進み具合と要約のターミナル表示（BR9.1、FR5.6）。1段階1行で、言語は --lang、整合の結果は OK / NG の文字で示す（色に頼らない）。
 */
final class SummaryPrinter {

    private final Messages messages;
    private final Language language;
    private final PrintWriter out;

    SummaryPrinter(Messages messages, Language language, PrintWriter out) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.language = Objects.requireNonNull(language, "language");
        this.out = Objects.requireNonNull(out, "out");
    }

    /** ①規模計測の行。 */
    void measured(int files, int methods) {
        line(MessageKey.PROGRESS_MEASURE, files, methods);
    }

    /** ②到達解析の行。 */
    void reached(int features, int callSites) {
        line(MessageKey.PROGRESS_REACH, features, callSites);
    }

    /** ③按分と出力の行。 */
    void allocated(AllocationResult result) {
        line(MessageKey.PROGRESS_ALLOCATE, result.reconciliation().status().name());
    }

    /**
     * 要約の行（総量の整合、NG のときは行の種類ごとの差、未解決・解析不可の件数、出力先）。
     *
     * @param result 按分の結果
     * @param unresolved 未解決の呼び出しの件数
     * @param unparsed 解析できなかったファイルの件数
     * @param runDirectory 実行のディレクトリ
     */
    void summary(AllocationResult result, long unresolved, long unparsed, Path runDirectory) {
        String status;
        if (result.reconciliation().isOk()) {
            status = "OK";
        } else {
            FractionalCounts diff = result.reconciliation().diff();
            status = messages.text(
                    MessageKey.SUMMARY_NG_DIFF,
                    language,
                    diff.code().toString(),
                    diff.comment().toString(),
                    diff.blank().toString());
        }
        line(MessageKey.SUMMARY, status, unresolved, unparsed, runDirectory.toString());
    }

    /** 文言の鍵の1行。 */
    void line(MessageKey key, Object... args) {
        out.println(messages.text(key, language, args));
        out.flush();
    }

    /**
     * 英語の文言が欠けて日本語に戻した鍵を、MESSAGE_FALLBACK の診断にする（BR10.1。鍵ごとに1回）。
     *
     * @param messages 文言
     * @return 診断（なければ空）
     */
    static List<Diagnostic> fallbackDiagnostics(Messages messages) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        for (MessageKey key : messages.fallbackKeys()) {
            diagnostics.add(Diagnostic.info(
                    DiagnosticKind.MESSAGE_FALLBACK,
                    null,
                    null,
                    "no English text for " + key.name() + "; Japanese was used"));
        }
        return diagnostics;
    }
}
