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
package cherry.fsa.app;

import cherry.fsa.cli.FsaCommandLine;
import cherry.fsa.messages.Messages;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.PrintWriter;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import picocli.CommandLine;

/**
 * 入口の {@link ApplicationRunner}。引数を picocli に渡すだけで、例外を外へ出さない（NFR7.6、NFR8.3）。
 */
final class FsaRunner implements ApplicationRunner {

    private final CommandLine.IFactory factory;
    private final Messages messages;
    private final ExitCodeHolder exitCodeHolder;

    FsaRunner(CommandLine.IFactory factory, Messages messages, ExitCodeHolder exitCodeHolder) {
        this.factory = factory;
        this.messages = messages;
        this.exitCodeHolder = exitCodeHolder;
    }

    @Override
    public void run(ApplicationArguments args) {
        PrintWriter out = writer(System.out);
        PrintWriter err = writer(System.err);
        try {
            exitCodeHolder.set(FsaCommandLine.execute(factory, messages, out, err, args.getSourceArgs()));
        } catch (RuntimeException e) {
            err.println("内部エラー：" + e.getClass().getName());
            exitCodeHolder.set(FsaCommandLine.EXIT_INTERNAL_ERROR);
        } finally {
            out.flush();
            err.flush();
        }
    }

    /** 端末の文字コード（stdout.encoding / stderr.encoding）で書く。 */
    private static PrintWriter writer(PrintStream stream) {
        return new PrintWriter(new OutputStreamWriter(stream, stream.charset()), true);
    }
}
