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

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.callgraph.CallGraphBuilder;
import cherry.fsa.cli.AnalyzeCommand;
import cherry.fsa.cli.ReportCommand;
import cherry.fsa.cli.SuggestEntrypointsCommand;
import cherry.fsa.cli.ToolVersion;
import cherry.fsa.cli.VerboseLogging;
import cherry.fsa.definition.DefinitionLoader;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.messages.Messages;
import cherry.fsa.reach.ReachabilityAnalyzer;
import cherry.fsa.report.ReportWriter;
import cherry.fsa.run.RunStore;
import cherry.fsa.scan.ProjectScanner;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.suggest.EntrypointSuggester;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;
import picocli.CommandLine;
import picocli.spring.PicocliSpringFactory;

/**
 * 部品の実装を Spring に登録する設定（NFR8.2：部品の中には Spring のアノテーションを書かず、登録はここだけで行う）。
 */
@Configuration(proxyBeanMethods = false)
class FsaConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    Messages messages() {
        return Messages.create();
    }

    @Bean
    DefinitionLoader definitionLoader() {
        return DefinitionLoader.create();
    }

    @Bean
    ProjectScanner projectScanner() {
        return ProjectScanner.create();
    }

    @Bean
    RunStore runStore(Clock clock) {
        return RunStore.create(clock, new SecureRandom(), ToolVersion.current());
    }

    @Bean
    LineClassifier lineClassifier() {
        return LineClassifier.create();
    }

    @Bean
    StructureAnalyzer structureAnalyzer() {
        return StructureAnalyzer.create();
    }

    @Bean
    CallGraphBuilder callGraphBuilder() {
        // 初版の本番の構成では、呼び出しを補う差し込み口（CallEdgeContributor）を1つも登録しない（BR5.1・FR3.5）
        return CallGraphBuilder.create(List.of());
    }

    @Bean
    ReachabilityAnalyzer reachabilityAnalyzer() {
        return ReachabilityAnalyzer.create();
    }

    @Bean
    AllocationEngine allocationEngine() {
        return AllocationEngine.create();
    }

    @Bean
    ReportWriter reportWriter(Messages messages) {
        return ReportWriter.create(messages);
    }

    /** {@code --verbose} のとき、cherry.fsa を DEBUG、ほかを WARN にする（出力先は logback-spring.xml の標準エラーだけ）。 */
    @Bean
    VerboseLogging verboseLogging(ApplicationContext context) {
        return () -> {
            // 動いているアプリケーションの文脈は必ずクラスローダーを持つ（なければ既定のクラスローダーを返す）
            LoggingSystem loggingSystem = LoggingSystem.get(Objects.requireNonNull(context.getClassLoader()));
            loggingSystem.setLogLevel(LoggingSystem.ROOT_LOGGER_NAME, LogLevel.WARN);
            loggingSystem.setLogLevel("cherry.fsa", LogLevel.DEBUG);
        };
    }

    /** 1回の実行ごとに作り直すコマンド（picocli がオプションの値を書き込むため）。 */
    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    AnalyzeCommand analyzeCommand(
            DefinitionLoader definitionLoader,
            ProjectScanner projectScanner,
            RunStore runStore,
            LineClassifier lineClassifier,
            StructureAnalyzer structureAnalyzer,
            CallGraphBuilder callGraphBuilder,
            ReachabilityAnalyzer reachabilityAnalyzer,
            AllocationEngine allocationEngine,
            ReportWriter reportWriter,
            Messages messages,
            VerboseLogging verboseLogging) {
        return new AnalyzeCommand(
                definitionLoader,
                projectScanner,
                runStore,
                lineClassifier,
                structureAnalyzer,
                callGraphBuilder,
                reachabilityAnalyzer,
                allocationEngine,
                reportWriter,
                messages,
                verboseLogging);
    }

    /** 1回の実行ごとに作り直すコマンド（picocli がオプションの値を書き込むため）。 */
    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    ReportCommand reportCommand(
            DefinitionLoader definitionLoader,
            RunStore runStore,
            AllocationEngine allocationEngine,
            ReportWriter reportWriter,
            Messages messages,
            VerboseLogging verboseLogging) {
        return new ReportCommand(definitionLoader, runStore, allocationEngine, reportWriter, messages, verboseLogging);
    }

    @Bean
    EntrypointSuggester entrypointSuggester() {
        // ひな形の先頭のコメントに書く版は cli の ToolVersion から取って渡す（suggest から cli に依存しない。security-design.md 1）
        return EntrypointSuggester.create(ToolVersion.current());
    }

    /** 1回の実行ごとに作り直すコマンド（picocli がオプションの値を書き込むため）。 */
    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    SuggestEntrypointsCommand suggestEntrypointsCommand(
            ProjectScanner projectScanner,
            LineClassifier lineClassifier,
            StructureAnalyzer structureAnalyzer,
            EntrypointSuggester entrypointSuggester,
            Messages messages) {
        return new SuggestEntrypointsCommand(
                projectScanner, lineClassifier, structureAnalyzer, entrypointSuggester, messages);
    }

    @Bean
    CommandLine.IFactory picocliFactory(ApplicationContext context) {
        return new PicocliSpringFactory(context);
    }

    @Bean
    ExitCodeHolder exitCodeHolder() {
        return new ExitCodeHolder();
    }

    @Bean
    FsaRunner fsaRunner(CommandLine.IFactory picocliFactory, Messages messages, ExitCodeHolder exitCodeHolder) {
        return new FsaRunner(picocliFactory, messages, exitCodeHolder);
    }
}
