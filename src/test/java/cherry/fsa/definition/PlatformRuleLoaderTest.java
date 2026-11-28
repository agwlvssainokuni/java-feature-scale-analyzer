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
package cherry.fsa.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 基盤コード定義の読み込みのテスト（FR1.3、BR4.1〜BR4.5）。 */
class PlatformRuleLoaderTest {

    private final DefinitionLoader loader = DefinitionLoader.create();

    @TempDir
    Path temp;

    private static Path fixture(String name) throws URISyntaxException {
        return Path.of(PlatformRuleLoaderTest.class
                .getResource("/fixtures/inputs/definitions/" + name)
                .toURI());
    }

    private Path write(String name, String content) throws IOException {
        Path file = temp.resolve(name);
        Files.writeString(file, content);
        return file;
    }

    private FsaInputException loadError(String name, String content) throws IOException {
        Path file = write(name, content);
        try {
            loader.loadPlatformRules(file);
        } catch (FsaInputException e) {
            return e;
        }
        throw new AssertionError("expected FsaInputException");
    }

    /** sourceFile と sourceLine を除いた形（3形式で同じになるもの）。 */
    private static List<PlatformRuleInput> withoutSource(List<PlatformRule> rules) {
        return rules.stream().map(PlatformRule::toInput).toList();
    }

    @Test
    void threeFormatsGiveTheSameRules() throws URISyntaxException {
        List<PlatformRule> yaml = loader.loadPlatformRules(fixture("platform.yaml"));
        List<PlatformRule> json = loader.loadPlatformRules(fixture("platform.json"));
        List<PlatformRule> csv = loader.loadPlatformRules(fixture("platform.csv"));

        assertThat(withoutSource(json)).isEqualTo(withoutSource(yaml));
        assertThat(withoutSource(csv)).isEqualTo(withoutSource(yaml));
        assertThat(yaml)
                .extracting(
                        PlatformRule::ruleId, PlatformRule::granularity, PlatformRule::matchBy, PlatformRule::pattern)
                .containsExactly(
                        tuple("common-util", Granularity.FILE, MatchBy.GLOB, "**/common/**/*.java"),
                        tuple("rule-2", Granularity.CLASS, MatchBy.PACKAGE, "cherry.app.common"),
                        tuple("rule-3", Granularity.CLASS, MatchBy.SUFFIX, "Util"),
                        tuple(
                                "rule-4",
                                Granularity.CLASS,
                                MatchBy.ANNOTATION,
                                "org.springframework.context.annotation.Configuration"),
                        tuple("rule-5", Granularity.CLASS, MatchBy.FQCN, "cherry.app.Outer$Inner"),
                        tuple(
                                "rule-6",
                                Granularity.METHOD,
                                MatchBy.SIGNATURE,
                                "cherry.app.order.OrderService#audit(java.lang.String,int)"),
                        tuple(
                                "all-saves",
                                Granularity.METHOD,
                                MatchBy.SIGNATURE,
                                "cherry.app.order.OrderService#save"));
    }

    @Test
    void sourceFileAndLineAreWhereTheRuleStarts() throws URISyntaxException {
        Path yamlFile = fixture("platform.yaml");
        Path csvFile = fixture("platform.csv");

        List<PlatformRule> yaml = loader.loadPlatformRules(yamlFile);
        List<PlatformRule> csv = loader.loadPlatformRules(csvFile);

        assertThat(yaml).extracting(PlatformRule::sourceLine).containsExactly(4, 6, 7, 8, 9, 10, 11);
        assertThat(yaml).allSatisfy(r -> assertThat(r.sourceFile()).isEqualTo(yamlFile));
        // CSV は、その行が始まるファイルの行（空の行は読み飛ばすが、行番号は数える）
        assertThat(csv).extracting(PlatformRule::sourceLine).containsExactly(2, 3, 4, 6, 7, 8, 9);
    }

    @Test
    void zeroRulesIsAllowed() throws IOException {
        assertThat(loader.loadPlatformRules(write("p.yaml", "rules: []\n"))).isEmpty();
        assertThat(loader.loadPlatformRules(write("p.csv", "id,granularity,matchBy,pattern\n")))
                .isEmpty();
    }

    @Test
    void ruleWithTwoOrNoTargetsIsError() throws IOException {
        FsaInputException e = loadError("p.yaml", """
                rules:
                  - file: "**/a/**"
                    class: { suffix: Util }
                  - id: x
                  - class: { suffix: Util, package: a.b }
                  - class: {}
                """);

        assertThat(e.problems())
                .extracting(InputProblem::line, InputProblem::item)
                .containsExactly(
                        tuple(2, "rules[0]"),
                        tuple(4, "rules[1]"),
                        tuple(5, "rules[2].class"),
                        tuple(6, "rules[3].class"));
        assertThat(e.problems().get(0).reason()).contains("2つ以上");
        assertThat(e.problems().get(1).reason()).contains("どれもありません");
    }

    @Test
    void simpleAnnotationNameAndBadValuesShowHowToWriteThem() throws IOException {
        FsaInputException e = loadError("p.yaml", """
                rules:
                  - class: { annotation: Configuration }
                  - class: { fqcn: Outer }
                  - class: { package: "a..b" }
                  - class: { suffix: "U-til" }
                  - file: "src/[ab]/*.java"
                  - method: "a.C#m(String)"
                  - class: { other: x }
                """);

        assertThat(e.problems())
                .extracting(InputProblem::fix)
                .satisfiesExactly(
                        fix -> assertThat(fix).contains("FQCN", "org.springframework.context.annotation.Configuration"),
                        fix -> assertThat(fix).contains("FQCN"),
                        fix -> assertThat(fix).contains("パッケージ名"),
                        fix -> assertThat(fix).contains("識別子"),
                        fix -> assertThat(fix).contains("**・*・?"),
                        fix -> assertThat(fix).contains("java.lang.String"),
                        fix -> assertThat(fix).contains("package・fqcn・suffix・annotation"),
                        fix -> assertThat(fix).contains("どれか1つだけ"));
    }

    @Test
    void duplicateIdsAreErrors() throws IOException {
        FsaInputException e = loadError("p.yaml", """
                rules:
                  - id: rule-2
                    class: { suffix: A }
                  - class: { suffix: B }
                  - id: "bad id"
                    class: { suffix: C }
                """);

        assertThat(e.problems())
                .extracting(InputProblem::line, InputProblem::item)
                .containsExactly(tuple(4, "rules[1].id"), tuple(5, "rules[2].id"));
        assertThat(e.problems().get(0).reason()).contains("rule-2", "重複");
    }

    @Test
    void csvHeaderColumnsAndCombinationsAreChecked() throws IOException {
        assertThat(loadError("p.csv", "id,matchBy,granularity,pattern\n").reason())
                .contains("見出し");
        assertThat(loadError("p.csv", "").reason()).contains("空");

        FsaInputException e = loadError("p.csv", """
                id,granularity,matchBy,pattern
                ,FILE,GLOB
                ,file,glob,**/a/**
                ,FILE,SUFFIX,Util
                ,CLASS,ANNOTATION,Configuration
                x,CLASS,SUFFIX,A
                x,CLASS,SUFFIX,B
                """);

        assertThat(e.problems())
                .extracting(InputProblem::line, InputProblem::item)
                .containsExactly(
                        tuple(2, "rules[0]"),
                        tuple(3, "rules[1].granularity"),
                        tuple(4, "rules[2].granularity"),
                        tuple(5, "rules[3].pattern"),
                        tuple(7, "rules[5].id"));
        assertThat(e.problems().getFirst().reason()).contains("列の数");
    }

    @Test
    void wrongExtensionOrMissingRulesIsError() throws IOException {
        assertThat(loadError("p.txt", "rules: []\n").item()).isEqualTo("--platform");
        assertThat(loadError("p.yaml", "schemaVersion: \"1.0\"\n").reason()).contains("rules がありません");
        assertThat(loadError("p.yaml", "").reason()).contains("空");
        assertThat(loadError("p.json", "{\"rules\": {}}").reason()).contains("並び");
        assertThat(loadError("p.yaml", "rules: [x]\n").reason()).contains("対応表");
        assertThat(loadError("p.yaml", "rules:\n  - file: 3\n").reason()).contains("文字列");
        assertThat(loadError("p.csv", "id,granularity,matchBy,pattern\n,FILE,GLOB,\"x\n")
                        .reason())
                .contains("CSV");
        assertThat(loadError("p.yaml", "rules: !!seq []\n").reason()).contains("型の指定");
        assertThatThrownBy(() -> loader.loadPlatformRules(temp.resolve("none.csv")))
                .isInstanceOfSatisfying(
                        FsaInputException.class, ex -> assertThat(ex.item()).isEqualTo("--platform"));
    }

    @Test
    void ruleRejectsDisallowedCombination() {
        assertThatThrownBy(() -> new PlatformRule("r", Granularity.FILE, MatchBy.SUFFIX, "x", Path.of("p"), 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PlatformRule("r", Granularity.FILE, MatchBy.GLOB, "x", Path.of("p"), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
