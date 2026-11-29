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
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import picocli.CommandLine;
import picocli.CommandLine.Model.ArgSpec;
import picocli.CommandLine.Model.OptionSpec;
import picocli.CommandLine.ParseResult;

/**
 * picocli のコマンドを組み立てて実行し、終了コードを決める（BR10.3、reliability-design.md 1）。
 *
 * <p>入力の誤り（引数の誤りと FsaInputException）は 1、総量の不整合はコマンドが返す 2、それ以外の例外は 3。例外は外へ出さない。
 */
public final class FsaCommandLine {

    private static final Logger LOG = LoggerFactory.getLogger(FsaCommandLine.class);

    /** 入力の誤りの終了コード。 */
    public static final int EXIT_INPUT_ERROR = 1;

    /** 予期しない内部エラーの終了コード。 */
    public static final int EXIT_INTERNAL_ERROR = 3;

    private FsaCommandLine() {}

    /**
     * コマンドを実行する。
     *
     * @param factory コマンドを作る仕組み（Spring の連携か、テストの偽物）
     * @param messages 文言
     * @param out 標準出力
     * @param err 標準エラー
     * @param args 引数
     * @return 終了コード（0 / 1 / 2 / 3）
     */
    public static int execute(
            CommandLine.IFactory factory, Messages messages, PrintWriter out, PrintWriter err, String... args) {
        Objects.requireNonNull(messages, "messages");
        Language language = Language.JA;
        try {
            CommandLine commandLine = new CommandLine(FsaCommand.class, factory);
            commandLine.setOut(out);
            commandLine.setErr(err);
            commandLine.setParameterExceptionHandler((ex, arguments) -> {
                printParameterError(ex, messages, language, ex.getCommandLine().getErr());
                return EXIT_INPUT_ERROR;
            });
            commandLine.setExecutionExceptionHandler((ex, cl, parseResult) -> {
                PrintWriter errWriter = cl.getErr();
                if (ex instanceof FsaInputException input) {
                    printInputError(input, messages, language, errWriter);
                    return EXIT_INPUT_ERROR;
                }
                printInternalError(ex, messages, language, errWriter, isVerbose(parseResult));
                return EXIT_INTERNAL_ERROR;
            });
            int code = commandLine.execute(args);
            out.flush();
            err.flush();
            return code;
        } catch (RuntimeException e) {
            // コマンドの組み立てそのものの失敗（ツールの不具合）
            printInternalError(e, messages, language, err, false);
            return EXIT_INTERNAL_ERROR;
        }
    }

    private static boolean isVerbose(ParseResult parseResult) {
        ParseResult current = parseResult;
        while (current != null) {
            if (current.hasMatchedOption("--verbose")) {
                return true;
            }
            current = current.subcommand();
        }
        return false;
    }

    private static void printParameterError(
            CommandLine.ParameterException ex, Messages messages, Language language, PrintWriter err) {
        String line;
        if (ex instanceof CommandLine.MissingParameterException missing) {
            String names =
                    missing.getMissing().stream().map(FsaCommandLine::nameOf).collect(Collectors.joining(", "));
            line = messages.text(MessageKey.ERROR_MISSING_OPTION, language, names);
        } else if (ex instanceof CommandLine.UnmatchedArgumentException unmatched) {
            List<String> arguments = unmatched.getUnmatched();
            boolean topLevel = ex.getCommandLine().getCommandSpec().userObject() instanceof FsaCommand;
            if (topLevel && !arguments.isEmpty() && !arguments.getFirst().startsWith("-")) {
                // BR9.2・FR7.1：知らないサブコマンドは、使えるサブコマンドの一覧を示して終了コード 1
                line = messages.text(
                        MessageKey.ERROR_UNKNOWN_SUBCOMMAND, language, DisplayText.quote(arguments.getFirst()));
            } else {
                line = messages.text(
                        MessageKey.ERROR_UNKNOWN_ARGUMENT, language, DisplayText.quote(String.join(" ", arguments)));
            }
        } else if (ex.getCommandLine().getCommandSpec().userObject() instanceof FsaCommand) {
            line = messages.text(MessageKey.ERROR_SUBCOMMAND_REQUIRED, language);
        } else {
            line = messages.text(MessageKey.ERROR_ARGUMENT, language, ex.getMessage());
        }
        err.println(line);
        err.println(messages.text(MessageKey.ERROR_ARGUMENT_FIX, language));
        err.flush();
    }

    private static String nameOf(ArgSpec spec) {
        return spec instanceof OptionSpec option ? option.longestName() : spec.paramLabel();
    }

    /** 入力の誤りを、集めた分（最大 20 件と「ほかに N 件」）まとめて書く（u4 の BR6.1）。 */
    private static void printInputError(FsaInputException ex, Messages messages, Language language, PrintWriter err) {
        InputErrorPrinter.print(ex, messages, language, err);
        LOG.debug("input error", ex);
    }

    private static void printInternalError(
            Exception ex, Messages messages, Language language, PrintWriter err, boolean verbose) {
        // BR9.3：例外の種類と短い説明（DisplayText で加工）。スタックトレースは --verbose のときだけ
        String cause =
                ex.getClass().getName() + (ex.getMessage() == null ? "" : ": " + DisplayText.quote(ex.getMessage()));
        err.println(messages.text(MessageKey.ERROR_INTERNAL, language, cause));
        if (verbose) {
            // スタックトレースは --verbose のときだけ出す（NFR5.11）
            ex.printStackTrace(err);
        }
        err.flush();
    }
}
