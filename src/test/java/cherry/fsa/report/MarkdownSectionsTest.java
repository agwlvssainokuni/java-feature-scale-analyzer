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
package cherry.fsa.report;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import cherry.fsa.report.ReportModel.SettingLine;
import cherry.fsa.report.ReportModel.UnparsedFile;
import cherry.fsa.report.ReportModel.UnresolvedSample;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** md の6節の中身（BR8.3、FR5.5、Q3、NFR10.12）。 */
class MarkdownSectionsTest {

    private final MarkdownReportWriter writer = new MarkdownReportWriter(Messages.create());

    private static final MethodSignature RUN = new MethodSignature("a.Util", "run", List.of());
    private static final MethodSignature SAVE = new MethodSignature("a.Service", "save", List.of());

    private static AllocationResult allocate(long extraLines) {
        return AllocationEngine.create()
                .allocate(new AllocationInput(
                        "20261128T100000Z-00000002",
                        AllocationMode.CALL_COUNT,
                        List.of(new FeatureInput("F|1", null)),
                        List.of(
                                new FileInput(
                                        "a/Util.java",
                                        ParseStatus.PARSED,
                                        new LineCounts(4, 0, 0),
                                        LineCounts.ZERO,
                                        LineCounts.ZERO),
                                new FileInput(
                                        "a/Service.java",
                                        ParseStatus.PARSED,
                                        new LineCounts(3 + extraLines, 0, 0),
                                        LineCounts.ZERO,
                                        LineCounts.ZERO)),
                        List.of(
                                new MethodInput(
                                        RUN,
                                        "a/Util.java",
                                        "a.Util",
                                        List.of(),
                                        ImplicitRole.NORMAL,
                                        new LineCounts(4, 0, 0)),
                                new MethodInput(
                                        SAVE,
                                        "a/Service.java",
                                        "a.Service",
                                        List.of(),
                                        ImplicitRole.NORMAL,
                                        new LineCounts(3, 0, 0))),
                        List.of(
                                new ReachInput("F|1", SAVE, ReachKind.ENTRY_POINT, 0),
                                new ReachInput("F|1", RUN, ReachKind.DIRECT, 1)),
                        List.of(new PlatformRuleInput("util", Granularity.CLASS, "Util", MatchBy.SUFFIX)),
                        List.of()));
    }

    private static ReportModel model(
            AllocationResult result, Map<String, Integer> counts, List<UnresolvedSample> samples, boolean guarded) {
        return new ReportModel(
                result.runId(),
                "1.0",
                "0.1.0",
                Instant.parse("2026-11-28T10:00:00Z"),
                result,
                Map.of(),
                "20261128T090000Z-00000001",
                List.of(
                        new SettingLine("allocation", "CALL_COUNT", "argument"),
                        new SettingLine("projectRoot", "/work/a|b\nc", "sourceRun")),
                counts,
                samples,
                List.of(new UnparsedFile("a/Broken.java", "syntax | error"), new UnparsedFile("b/Other.java", "")),
                guarded);
    }

    @Test
    void reviewListsAtMostFiftyPerReasonAndCountsTheRest() {
        List<UnresolvedSample> samples = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            samples.add(new UnresolvedSample("NOT_IN_SOURCE", "a/Service.java", i, "a.Service#save()", "x" + i + "()"));
        }
        samples.add(new UnresolvedSample("DYNAMIC", "a/Service.java", 99, "a.Service#save()", "m.invoke(o)"));
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("NOT_IN_SOURCE", 73);
        counts.put("DYNAMIC", 1);

        String content = writer.render(model(allocate(0), counts, samples, false), Language.JA);

        assertThat(content).contains("| NOT_IN_SOURCE | 73 |", "| DYNAMIC | 1 |");
        assertThat(content).contains("#### NOT_IN_SOURCE（73 件）", "#### DYNAMIC（1 件）");
        assertThat(content).contains("| a/Service.java | 50 | a.Service#save() | x50() |");
        assertThat(content).contains("ほかに 23 件あります。すべては intermediate/unresolved.jsonl を見てください。");
        assertThat(content.split("ほかに", -1)).hasSize(2);
        // 解析できなかったファイルは全件
        assertThat(content).contains("| a/Broken.java | syntax \\| error |", "| b/Other.java |  |");
    }

    @Test
    void reviewSaysNoneWhenThereIsNothingToCheck() {
        ReportModel model = new ReportModel(
                "r",
                "1.0",
                "0.1.0",
                Instant.parse("2026-11-28T10:00:00Z"),
                allocate(0),
                Map.of(),
                null,
                List.of(),
                Map.of(),
                List.of(),
                List.of(),
                false);

        String content = writer.render(model, Language.JA);

        assertThat(content).contains("未解決の呼び出しはありません。", "解析できなかったファイルはありません。");
        assertThat(content).doesNotContain("### 使った設定", "元の実行ID");
    }

    @Test
    void valuesDoNotBreakTheTables() {
        String content = writer.render(model(allocate(0), Map.of(), List.of(), false), Language.JA);

        // 機能 ID の | は \| に、設定の値の改行は見える形にする（DisplayText）
        assertThat(content).contains("| F\\|1 | 3.00 |");
        assertThat(content).contains("| projectRoot | /work/a\\|b\\u000Ac | sourceRun |");
        assertThat(content.lines().filter(l -> l.startsWith("|")))
                .allSatisfy(l -> assertThat(l).endsWith("|"));
    }

    @Test
    void platformSectionListsEachRuleAndTheTotal() {
        String content = writer.render(model(allocate(0), Map.of(), List.of(), false), Language.JA);

        assertThat(content).contains("| util | 4.00 | 0.00 | 0.00 |", "| 合計 | 4.00 | 0.00 | 0.00 |");
        assertThat(content.indexOf("## 基盤・共通枠")).isLessThan(content.indexOf("| util |"));
    }

    @Test
    void methodSectionCarriesTheModeSourceRunSettingsAndCsvNote() {
        String guarded = writer.render(model(allocate(0), Map.of(), List.of(), true), Language.JA);
        String plain = writer.render(model(allocate(0), Map.of(), List.of(), false), Language.JA);

        assertThat(guarded).contains("- 按分の方式：CALL_COUNT", "- 元の実行ID：20261128T090000Z-00000001");
        assertThat(guarded).contains("| allocation | CALL_COUNT | argument |");
        assertThat(guarded).contains("先頭に ' を付けました");
        assertThat(plain).contains("- csv：先頭に ' を付けた値はありません。");
        assertThat(guarded.indexOf("## 算出方法")).isGreaterThan(guarded.indexOf("## 要確認"));
    }

    @Test
    void ngShowsTheExactSumOfEachTarget() {
        String content = writer.render(model(allocate(1), Map.of(), List.of(), false), Language.JA);

        assertThat(content).contains("| code | 8 | 7.00 | 1 | NG |", "総合の判定：NG");
        assertThat(content).contains("### 行き先ごとの合計（正確な値）", "| 機能 F\\|1 | 3 | 0 | 0 |", "| 基盤（PLATFORM） | 4 | 0 | 0 |");
    }
}
