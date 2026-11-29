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

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * u6 の suggest-entrypoints の end-to-end のテスト（FR6.1 の2つの受け入れ基準、NFR3・NFR4・NFR9、code-generation-plan.md の Step 9）。
 *
 * <p>フィクスチャ（{@code src/test/resources/fixtures/suggest/}）は読むだけなので、写さずにそのまま対象ルートにする。
 */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(60)
class SuggestEndToEndTest {

    @TempDir
    Path temp;

    private static Path fixture(String name) {
        URL resource = SuggestEndToEndTest.class.getResource("/fixtures/suggest/" + name);
        assertThat(resource).as("fixture " + name).isNotNull();
        try {
            return Path.of(resource.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException("bad fixture location: " + resource, e);
        }
    }

    private static int suggest(Path project, Path output) {
        return FsaApplication.run(
                new String[] {"suggest-entrypoints", "--project-root", project.toString(), "--output", output.toString()
                });
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    @Test
    void basicFixtureGivesAllFiveKindsAndTheTemplateGoesStraightIntoAnalyze(CapturedOutput output) throws IOException {
        Path project = fixture("suggest-basic");
        Path template = temp.resolve("entrypoints.yaml");

        assertThat(suggest(project, template)).isZero();

        assertThat(output.getOut())
                .contains("候補：リクエストマッピング 2 件、イベントリスナー 1 件、定期実行 1 件、CommandLineRunner・ApplicationRunner 2 件（合計 6 件）")
                .contains("ひな形を書きました：");
        String yaml = read(template);
        assertThat(yaml)
                .startsWith("# fsa ")
                .contains("featureId: \"ORDER_CONTROLLER_SHOW\"")
                .contains("description: \"GET /orders/{id}\"")
                .contains("method: \"com.example.shop.OrderController#show(java.lang.String)\"")
                .contains("description: \"POST /orders\"")
                .contains("method: \"com.example.shop.OrderController#place(com.example.shop.OrderForm)\"")
                .contains("description: \"@EventListener\"")
                .contains("description: \"@Scheduled\"")
                .contains("description: \"CommandLineRunner\"")
                .contains("method: \"com.example.shop.StartupRunner#run(java.lang.String[])\"")
                .contains("description: \"ApplicationRunner\"")
                .doesNotContain("\r");

        // FR6.1 の1つめの受け入れ基準：ひな形を直さずに analyze に渡して読める
        int code = FsaApplication.run(new String[] {
            "analyze",
            "--project-root",
            project.toString(),
            "--entrypoints",
            template.toString(),
            "--output-dir",
            temp.resolve("out").toString()
        });
        assertThat(code).isZero();
        assertThat(output.getErr()).doesNotContain("入力の誤り").doesNotContain("当てはまるメソッドがありません");
    }

    @Test
    void composedAnnotationsAreFollowedTransitively(CapturedOutput output) throws IOException {
        Path template = temp.resolve("entrypoints.yaml");

        assertThat(suggest(fixture("suggest-composed"), template)).isZero();

        String yaml = read(template);
        assertThat(yaml)
                .contains("featureId: \"COMMAND_CONTROLLER_REGISTER\"")
                .contains("featureId: \"COMMAND_CONTROLLER_CANCEL\"")
                .contains("featureId: \"AFTER_COMMIT_ON_COMMITTED\"")
                .contains("description: \"@TransactionalEventListener\"");
        assertThat(yaml.lines().filter(line -> line.contains("description: \"POST /usecases\"")))
                .hasSize(2);
        assertThat(output.getOut()).contains("リクエストマッピング 2 件、イベントリスナー 1 件");
    }

    @Test
    void edgeFixtureNumbersCutsAndSkipsAndCountsTheBrokenFile(CapturedOutput output) throws IOException {
        Path template = temp.resolve("entrypoints.yaml");

        assertThat(suggest(fixture("suggest-edge"), template)).isZero();

        String yaml = read(template);
        List<String> ids = yaml.lines()
                .filter(line -> line.contains("featureId:"))
                .map(line -> line.substring(line.indexOf('"') + 1, line.lastIndexOf('"')))
                .toList();
        assertThat(ids).hasSize(5);
        assertThat(ids.subList(0, 3))
                .containsExactly("ORDER_CONTROLLER_LIST", "ORDER_CONTROLLER_LIST_2", "ORDER_CONTROLLER_LIST_3");
        assertThat(ids.get(3)).isEqualTo("HTTP_CLIENT_CONTROLLER_FETCH");
        // 64 文字で切り、切った後ろの _ を除く（64 文字目が _ のため 63 文字）
        assertThat(ids.get(4)).isEqualTo("THIS_CONTROLLER_HAS_A_VERY_LONG_NAME_THAT_GOES_ON_AND_ON_BEYOND");
        assertThat(yaml)
                .doesNotContain("notMapped")
                .doesNotContain("AbstractJobs")
                .doesNotContain("Broken");
        // NFR9：解析できないファイルがあっても続け、その数を表示する
        assertThat(output.getOut()).contains("解析できなかったファイルが 1 件あります");
    }

    @Test
    void noCandidatesPrintNoCandidatesAndWriteAnEmptyTemplateWithExitZero(CapturedOutput output) throws IOException {
        Path template = temp.resolve("entrypoints.yaml");

        // FR6.1 の2つめの受け入れ基準
        assertThat(suggest(fixture("suggest-none"), template)).isZero();

        assertThat(output.getOut()).contains("候補なし");
        assertThat(read(template)).contains("候補がありませんでした").endsWith("features: []\n");
    }

    @Test
    void existingOutputExitsOneAndIsNotOverwritten(CapturedOutput output) throws IOException {
        Path template = Files.writeString(temp.resolve("entrypoints.yaml"), "keep me\n");

        assertThat(suggest(fixture("suggest-basic"), template)).isEqualTo(1);

        assertThat(read(template)).isEqualTo("keep me\n");
        assertThat(output.getErr()).contains("出力先にファイルが既にあります").contains("別の --output を指定する");
        assertThat(output.getOut()).doesNotContain("構造の解析が終わりました");
    }

    @Test
    void sameInputWritesTheSameBytesTwice() throws IOException {
        Path first = temp.resolve("first.yaml");
        Path second = temp.resolve("second.yaml");

        assertThat(suggest(fixture("suggest-basic"), first)).isZero();
        assertThat(suggest(fixture("suggest-basic"), second)).isZero();

        assertThat(Files.readAllBytes(second)).isEqualTo(Files.readAllBytes(first));
    }
}
