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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.testing.InputFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 入力の end-to-end のテスト（FR1.1〜FR1.7、NFR10.8、code-generation-plan.md の Step 11）。マルチモジュールのフィクスチャに対してツールを起動する。
 *
 * <p>設定の出どころ（中間データ intermediate/run.json の sourceOfEachValue）は AnalyzeCommandTest で確かめ、ここでは引数が設定ファイルより優先した結果（出力先とレポートのルールのバージョン）を確かめる。
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(30)
class InputsEndToEndTest {

    @TempDir
    Path temp;

    private Path outputDir() {
        return temp.resolve("out");
    }

    private Path fixture(String name) throws IOException {
        return InputFixtures.copy(name, temp.resolve("project"));
    }

    private int analyze(Path project, String... extra) {
        List<String> args = new ArrayList<>(List.of(
                "analyze",
                "--project-root",
                project.toString(),
                "--entrypoints",
                project.resolve("entrypoints.yaml").toString(),
                "--output-dir",
                outputDir().toString()));
        args.addAll(List.of(extra));
        return FsaApplication.run(args.toArray(String[]::new));
    }

    private static String firstLine(CapturedOutput output) {
        return output.getOut().lines().findFirst().orElse("");
    }

    private Path onlyRunDirectory() throws IOException {
        try (Stream<Path> runs = Files.list(outputDir())) {
            List<Path> list = runs.toList();
            assertThat(list).hasSize(1);
            return list.getFirst();
        }
    }

    @Test
    void mavenMultiModuleCountsEveryModuleAndExcludeModuleRemovesNestedModules(CapturedOutput output)
            throws IOException {
        Path project = fixture("maven-multi");

        assertThat(analyze(project)).isZero();
        // core・web・web/api と、ルートの scripts/Gen.java の 4 件（core のテストコードは既定で外す）
        assertThat(firstLine(output)).startsWith("①規模計測が終わりました（ファイル 4 件");

        int length = output.getOut().length();
        assertThat(analyze(project, "--exclude-module", "web")).isZero();
        assertThat(output.getOut().substring(length)).startsWith("①規模計測が終わりました（ファイル 2 件");
    }

    @Test
    void gradleMultiModuleIncludesAreDetected(CapturedOutput output) throws IOException {
        Path project = fixture("gradle-multi/kts");

        assertThat(analyze(project, "--exclude-module", "web/api")).isZero();

        assertThat(firstLine(output)).startsWith("①規模計測が終わりました（ファイル 2 件");
        assertThat(output.getOut()).doesNotContain("モジュール：");
    }

    @Test
    void plainDirectoryReportsSingleModuleInTheSummary(CapturedOutput output) throws IOException {
        Path project = fixture("plain");

        assertThat(analyze(project)).isZero();

        List<String> lines = output.getOut().lines().toList();
        assertThat(lines.getLast())
                .isEqualTo("モジュール：ビルド定義（pom.xml・settings.gradle(.kts)）がないため、ルート直下を1つのモジュールとして扱いました。");
    }

    @Test
    void testCodeIsCountedOnlyWithIncludeTestsAndGeneratedCodeNever(CapturedOutput output) throws IOException {
        Path project = fixture("test-and-generated");

        assertThat(analyze(project)).isZero();
        assertThat(firstLine(output)).startsWith("①規模計測が終わりました（ファイル 1 件");

        int length = output.getOut().length();
        assertThat(analyze(project, "--include-tests")).isZero();
        // src/main・src/test・src/integrationTest・src/testFixtures の 4 件。build/generated の 2 件は入らない
        assertThat(output.getOut().substring(length)).startsWith("①規模計測が終わりました（ファイル 4 件");
    }

    @Test
    void missingFeatureIdExitsOneWithFileLineItemAndFixAndCreatesNothing(CapturedOutput output) throws IOException {
        Path project = fixture("maven-multi");
        Files.writeString(project.resolve("entrypoints.yaml"), """
                features:
                  - featureId: CORE_RUN
                    entrypoints:
                      - method: com.example.core.CoreService#run
                  - entrypoints:
                      - method: com.example.web.WebController#show
                """);

        int code = analyze(project);

        assertThat(code).isEqualTo(1);
        assertThat(output.getErr())
                .contains("入力の誤り：featureId がありません。")
                .contains("  ファイル：" + project.resolve("entrypoints.yaml"))
                .contains("  行：5")
                .contains("  項目：features[1].featureId")
                .contains("  直し方：featureId に英数字");
        assertThat(output.getOut()).isEmpty();
        assertThat(outputDir()).doesNotExist();
    }

    @Test
    void manyToManyEntrypointsAndAMissingClassWarnAndContinue(CapturedOutput output) throws IOException {
        Path project = fixture("maven-multi");
        Files.writeString(project.resolve("entrypoints.yaml"), """
                features:
                  - featureId: F1
                    entrypoints:
                      - method: com.example.core.CoreService#run
                      - method: com.example.web.WebController#show(java.lang.String)
                  - featureId: F2
                    entrypoints:
                      - method: com.example.core.CoreService#run
                      - method: com.example.missing.Nowhere#run
                """);

        int code = analyze(project);

        assertThat(code).isZero();
        assertThat(output.getErr()).contains("警告：機能 F2 の起点 com.example.missing.Nowhere#run に当てはまるメソッドがありません");
        String report = Files.readString(onlyRunDirectory().resolve("report.md"));
        // 1つの起点に2つの機能：CoreService#run（メソッドの code 3 行）は F1 と F2 に半分ずつ（ALLOCATED の 1.50）入り、
        // 同じファイルのメソッド外の code 3 行も同じ比で 1.50 ずつ入る（F2 の按分の分 3.00）。
        // 1つの機能に2つの起点：WebController#show（code 3 行）は F1 にだけ DIRECT で入る（F1 の直接到達 3.00）
        assertThat(report)
                .contains("| F1 | 9.00 | 24.00 | 3.00 | 3.00 | 6.00 |")
                .contains("| F2 | 3.00 | 8.00 | 1.00 | 0.00 | 3.00 |")
                .contains("総合の判定：OK");
    }

    @Test
    void argumentsWinOverTheConfigFile(CapturedOutput output) throws IOException {
        // 設定ファイルの projectRoot（../project）が指す先に写す
        assertThat(fixture("maven-multi")).isDirectory();
        Path config = temp.resolve("conf/fsa.yaml");
        Files.createDirectories(config.getParent());
        Files.writeString(config, """
                projectRoot: ../project
                entrypoints: ../project/entrypoints.yaml
                outputDir: ../from-config
                rulesetVersion: "2.0"
                excludeModules: [web]
                """);

        int code =
                FsaApplication.run(new String[] {"analyze", "--config", config.toString(), "--ruleset-version", "3.0"});

        assertThat(code).isZero();
        // 出力先と除外は設定ファイル（設定ファイルの場所から解く）、ルールのバージョンは引数
        assertThat(firstLine(output)).startsWith("①規模計測が終わりました（ファイル 2 件");
        try (Stream<Path> runs = Files.list(temp.resolve("from-config"))) {
            Path run = runs.findFirst().orElseThrow();
            assertThat(Files.readString(run.resolve("report.md"))).contains("- ルールのバージョン：3.0");
        }
    }

    @Test
    void errorsOfBothDefinitionFilesAreShownTogetherAndNothingIsCreated(CapturedOutput output) throws IOException {
        Path project = fixture("plain");
        Files.writeString(
                project.resolve("entrypoints.yaml"), "features:\n  - featureId: !!str F1\n    entrypoints: []\n");
        Path platform = temp.resolve("platform.csv");
        Files.writeString(platform, "id,granularity,matchBy,pattern\n,FILE,SUFFIX,Util\n");

        int code = analyze(project, "--platform", platform.toString());

        assertThat(code).isEqualTo(1);
        assertThat(output.getErr())
                .contains("型の指定")
                .contains("entrypoints が空です")
                .contains("granularity と matchBy の組「FILE,SUFFIX」は使えません")
                .contains("  ファイル：" + platform);
        assertThat(outputDir()).doesNotExist();
    }

    @Test
    void validPlatformDefinitionIsReadAndTheRunContinues(CapturedOutput output) throws IOException {
        Path project = fixture("plain");
        Path platform = temp.resolve("platform.yaml");
        Files.writeString(platform, "rules:\n  - class: { suffix: Service }\n  - file: \"**/plain/**\"\n");

        assertThat(analyze(project, "--platform", platform.toString())).isZero();
        assertThat(output.getErr()).isEmpty();
    }

    @Test
    void projectWithoutJavaFilesIsMeasuredAsZeroAndReconciles(CapturedOutput output) throws IOException {
        // 空の入力：Java のファイルが1つもないプロジェクト。起点は見つからない警告になり、0 件のまま総量の整合まで進む
        Path project = Files.createDirectories(temp.resolve("empty-project"));
        Files.writeString(project.resolve("README.txt"), "no java here\n");
        Files.writeString(project.resolve("entrypoints.yaml"), """
                features:
                  - featureId: F1
                    entrypoints:
                      - method: com.example.Nothing#run
                """);

        int code = analyze(project);

        assertThat(code).isZero();
        assertThat(firstLine(output)).startsWith("①規模計測が終わりました（ファイル 0 件、メソッド 0 件）");
        assertThat(output.getErr()).contains("警告：機能 F1 の起点 com.example.Nothing#run に当てはまるメソッドがありません");
        assertThat(Files.readString(onlyRunDirectory().resolve("report.md"))).contains("総合の判定：OK");
    }

    @Test
    void pomWithExternalEntityExitsOneWithoutReadingItAndCreatesNothing(CapturedOutput output) throws IOException {
        Path project = fixture("maven-multi");
        Path secret = temp.resolve("secret.txt");
        Files.writeString(secret, "TOP-SECRET");
        Files.writeString(project.resolve("pom.xml"), """
                <?xml version="1.0"?>
                <!DOCTYPE project [<!ENTITY xxe SYSTEM "%s">]>
                <project><modules><module>&xxe;</module></modules></project>
                """.formatted(secret.toUri()));

        int code = analyze(project);

        assertThat(code).isEqualTo(1);
        assertThat(output.getErr()).contains("DOCTYPE").doesNotContain("TOP-SECRET");
        assertThat(outputDir()).doesNotExist();
    }
}
