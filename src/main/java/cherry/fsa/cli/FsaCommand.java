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

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Spec;

/** 最上位のコマンド {@code fsa}（E1、BR9.2）。サブコマンドは analyze・suggest-entrypoints・report。 */
@Command(
        name = "fsa",
        mixinStandardHelpOptions = true,
        versionProvider = ToolVersion.class,
        description = "機能別のコード規模を計測します。",
        subcommands = {AnalyzeCommand.class, SuggestEntrypointsCommand.class, ReportCommand.class})
public final class FsaCommand implements Runnable {

    /** picocli が組み立てのときに入れる（run より前に必ず入る）。 */
    @Spec
    private @Nullable CommandSpec spec;

    @Override
    public void run() {
        // サブコマンドがないのは入力の誤り（終了コード 1）
        throw new CommandLine.ParameterException(Objects.requireNonNull(spec).commandLine(), "missing subcommand");
    }
}
