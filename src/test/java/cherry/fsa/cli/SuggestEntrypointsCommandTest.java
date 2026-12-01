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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.RunStore;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.suggest.EntrypointSuggester;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

/** suggest-entrypoints の流れ・表示・終了コード（BR4.1・BR3.2・BR3.3）のテスト。部品は本番のものを使い、列挙の呼び出しだけ数える。 */
class SuggestEntrypointsCommandTest {

    @TempDir
    Path temp;

    private Path project;
    private final AtomicInteger scans = new AtomicInteger();
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();

    @BeforeEach
    void setUp() throws IOException {
        project = Files.createDirectories(temp.resolve("project"));
    }

    private void source(String relativePath, String content) throws IOException {
        Path file = project.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    private int run(String... args) {
        ProjectScanner real = ProjectScanner.create();
        ProjectScanner counting = request -> {
            scans.incrementAndGet();
            return real.scan(request);
        };
        Messages messages = Messages.create();
        CommandLine.IFactory factory = new CommandLine.IFactory() {
            @Override
            public <K> K create(Class<K> type) throws Exception {
                if (type == SuggestEntrypointsCommand.class) {
                    return type.cast(new SuggestEntrypointsCommand(
                            counting,
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            EntrypointSuggester.create("0.1.0"),
                            messages));
                }
                if (type == ReportCommand.class) {
                    // report サブコマンド。picocli が組み立てのときに作る（このテストでは動かさない）
                    return type.cast(new ReportCommand(
                            DefinitionLoader.create(),
                            RunStore.create(Clock.systemUTC(), new Random(1), "test"),
                            AllocationEngine.create(),
                            ReportWriter.create(messages),
                            messages,
                            () -> {}));
                }
                if (type == AnalyzeCommand.class) {
                    // picocli が組み立てのときに作る（このテストでは動かさない）
                    return type.cast(new AnalyzeCommand(
                            DefinitionLoader.create(),
                            counting,
                            RunStore.create(Clock.systemUTC(), new Random(1), "test"),
                            LineClassifier.create(),
                            StructureAnalyzer.create(),
                            CallGraphBuilder.create(List.of()),
                            ReachabilityAnalyzer.create(),
                            AllocationEngine.create(),
                            ReportWriter.create(messages),
                            messages,
                            () -> {}));
                }
                return CommandLine.defaultFactory().create(type);
            }
        };
        return FsaCommandLine.execute(factory, messages, new PrintWriter(out), new PrintWriter(err), args);
    }

    private String[] args(Path output, String... extra) {
        List<String> all = new java.util.ArrayList<>(
                List.of("suggest-entrypoints", "--project-root", project.toString(), "--output", output.toString()));
        all.addAll(List.of(extra));
        return all.toArray(String[]::new);
    }

    @Test
    void candidatesAreCountedByKindAndTheTemplateIsWritten() throws IOException {
        source("src/main/java/a/Jobs.java", """
                package a;
                import org.springframework.context.event.EventListener;
                import org.springframework.scheduling.annotation.Scheduled;
                class Jobs {
                    @EventListener void on(Object e) {}
                    @Scheduled(fixedDelay = 1) void tick() {}
                    @Scheduled(fixedDelay = 2) void tock() {}
                }
                """);
        Path output = temp.resolve("entrypoints.yaml");

        int code = run(args(output));

        assertThat(code).isZero();
        assertThat(out.toString().lines().toList())
                .containsExactly(
                        "構造の解析が終わりました（ファイル 1 件、メソッド 3 件）",
                        "候補：リクエストマッピング 0 件、イベントリスナー 1 件、定期実行 2 件、CommandLineRunner・ApplicationRunner 0 件（合計 3 件）",
                        "ひな形を書きました：" + output.toString().replace(java.io.File.separatorChar, '/')
                                + "（機能 ID と説明は仮の値です。直してから analyze に渡してください）");
        assertThat(Files.readString(output)).contains("featureId: \"JOBS_TICK\"");
        assertThat(err.toString()).isEmpty();
    }

    @Test
    void noCandidatesPrintNoCandidatesAndWriteTheEmptyTemplate() throws IOException {
        source("src/main/java/a/Plain.java", "package a;\nclass Plain { void m() {} }\n");
        Path output = temp.resolve("entrypoints.yaml");

        int code = run(args(output));

        assertThat(code).isZero();
        assertThat(out.toString()).contains("候補なし");
        assertThat(Files.readString(output)).endsWith("features: []\n");
    }

    @Test
    void omittedOutputWritesTheTemplateToEntrypointsYamlInTheWorkingDirectory() throws IOException {
        // --output を省くと、picocli のフィールドは null のままで、既定の ./entrypoints.yaml（作業ディレクトリ）に書く。
        // 作業ディレクトリに同じ名前のファイルがあれば、上書きしないよう、このテストは動かさない
        Path defaultOutput = Path.of("").toAbsolutePath().resolve("entrypoints.yaml");
        Assumptions.assumeFalse(Files.exists(defaultOutput, LinkOption.NOFOLLOW_LINKS));
        source("src/main/java/a/Plain.java", "package a;\nclass Plain { void m() {} }\n");

        try {
            int code = run("suggest-entrypoints", "--project-root", project.toString());

            assertThat(code).isZero();
            assertThat(Files.readString(defaultOutput)).endsWith("features: []\n");
            assertThat(out.toString())
                    .contains("ひな形を書きました：" + defaultOutput.toString().replace(java.io.File.separatorChar, '/'));
            assertThat(err.toString()).isEmpty();
        } finally {
            Files.deleteIfExists(defaultOutput);
        }
    }

    @Test
    void existingOutputIsAnInputErrorBeforeAnyAnalysis() throws IOException {
        Path output = Files.writeString(temp.resolve("entrypoints.yaml"), "keep\n");

        int code = run(args(output));

        assertThat(code).isEqualTo(1);
        assertThat(scans).hasValue(0);
        assertThat(Files.readString(output)).isEqualTo("keep\n");
        assertThat(err.toString())
                .contains("入力の誤り：出力先にファイルが既にあります（上書きしません）。")
                .contains("  項目：--output")
                .contains("  直し方：別の --output を指定するか、既存のファイルを消してください。");
        assertThat(out.toString()).isEmpty();
    }

    @Test
    void missingOutputDirectoryAndMissingProjectRootAreInputErrors() {
        int missingDirectory = run(args(temp.resolve("no-such-dir/entrypoints.yaml")));
        assertThat(missingDirectory).isEqualTo(1);
        assertThat(err.toString()).contains("出力先のディレクトリがありません。");

        int missingRoot =
                run("suggest-entrypoints", "--output", temp.resolve("x.yaml").toString());
        assertThat(missingRoot).isEqualTo(1);
        assertThat(err.toString()).contains("必須の引数がありません：--project-root");
        assertThat(scans).hasValue(0);
    }

    @Test
    void unparsedFilesAreCountedAndTheRunContinues() throws IOException {
        source("src/main/java/a/Broken.java", "package a;\nclass Broken {\n");
        source("src/main/java/a/Jobs.java", """
                package a;
                import org.springframework.context.event.EventListener;
                class Jobs {
                    @EventListener void on(Object e) {}
                }
                """);
        Path output = temp.resolve("entrypoints.yaml");

        int code = run(args(output, "--lang", "ja"));

        assertThat(code).isZero();
        assertThat(out.toString())
                .contains("解析できなかったファイルが 1 件あります（そのファイルの候補は拾えません）。")
                .contains("イベントリスナー 1 件");
    }

    @Test
    void invalidLanguageIsRejectedBySettingsResolver() {
        int code = run(args(temp.resolve("x.yaml"), "--lang", "fr"));

        assertThat(code).isEqualTo(1);
        assertThat(err.toString()).contains("言語「fr」は使えません。");
        assertThat(scans).hasValue(0);
    }
}
