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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.allocation.AllocationEngine;
import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarkdownReportWriterTest {

    private final MarkdownReportWriter writer = new MarkdownReportWriter(Messages.create());

    @TempDir
    Path temp;

    /** 10 行のメソッドを、指定した機能が共有する入力。 */
    private static AllocationInput sharedTen(
            List<String> reachingFeatures, List<String> allFeatures, LineCounts totals) {
        MethodSignature shared = new MethodSignature("a.S", "validate", List.of());
        return new AllocationInput(
                "20261128T100000Z-00000001",
                AllocationMode.EQUAL_REACH,
                allFeatures.stream().map(id -> new FeatureInput(id, null)).toList(),
                List.of(new FileInput("a/S.java", ParseStatus.PARSED, totals, LineCounts.ZERO, LineCounts.ZERO)),
                List.of(new MethodInput(
                        shared, "a/S.java", "a.S", List.of(), ImplicitRole.NORMAL, new LineCounts(10, 0, 0))),
                reachingFeatures.stream()
                        .map(id -> new ReachInput(id, shared, ReachKind.DIRECT, 1))
                        .toList(),
                List.of(),
                List.of());
    }

    private static ReportModel model(AllocationResult result) {
        return new ReportModel(
                result.runId(),
                "1.0",
                "0.1.0",
                Instant.parse("2026-11-28T10:00:00Z"),
                result,
                Map.of(DiagnosticKind.CALL_UNRESOLVED, 3),
                null,
                List.of(),
                Map.of(),
                List.of(),
                List.of(),
                false);
    }

    private String render(AllocationInput input) {
        return writer.render(model(AllocationEngine.create().allocate(input)), Language.JA);
    }

    @Test
    void writesSixSectionsInJapanese() throws IOException {
        AllocationInput input = sharedTen(List.of("F1"), List.of("F1"), new LineCounts(10, 0, 0));
        AllocationResult result = AllocationEngine.create().allocate(input);

        Path written = writer.write(model(result), Language.JA, temp);

        assertThat(written).isEqualTo(temp.resolve("report.md"));
        String content = Files.readString(written);
        assertThat(content).contains("## 総量の整合", "## 機能別の規模", "- 実行ID：20261128T100000Z-00000001");
        assertThat(content).contains("未解決の呼び出し 3 件").doesNotContain("\r");
        assertThat(content.indexOf("## 総量の整合")).isLessThan(content.indexOf("## 機能別の規模"));
        // u5（BR8.3）：6節をこの順に書く
        List<String> headings = content.lines().filter(l -> l.startsWith("## ")).toList();
        assertThat(headings)
                .containsExactly("## 総量の整合", "## 機能別の規模", "## 基盤・共通枠", "## 未到達・未帰属・解析不可の枠", "## 要確認", "## 算出方法");
    }

    @Test
    void showsOkOrNg() {
        String ok = render(sharedTen(List.of("F1"), List.of("F1"), new LineCounts(10, 0, 0)));
        // 細工した入力：ファイルの合計が行き先の合計より 2 行多い
        String ng = render(sharedTen(List.of("F1"), List.of("F1"), new LineCounts(12, 0, 0)));

        assertThat(ok).contains("| code | 10 | 10.00 | 0 | OK |").contains("総合の判定：OK");
        assertThat(ng).contains("| code | 12 | 10.00 | 2 | NG |").contains("総合の判定：NG");
    }

    @Test
    void tenLinesForThreeFeaturesShowsRoundingNote() {
        String content =
                render(sharedTen(List.of("F1", "F2", "F3"), List.of("F1", "F2", "F3"), new LineCounts(10, 0, 0)));

        // u5（BR5.1・BR4.2）：機能の表に暗黙の紐づけと到達したメソッドの数の列を足した。注記の差は「全体総量 − 表示上の合計」で、
        // 文は rules.md の BR4.2 のとおり（u1 の「表示上の差 -0.01」から直した。全体総量は整数なのでそのまま）
        assertThat(content).contains("| F1 | 3.33 | 0.00 | 0.00 | 0.00 | 3.33 | 0.00 | 1 |");
        assertThat(content).contains("注記：表示は小数第2位で四捨五入しています。");
        assertThat(content).contains("- code：表示上の合計 9.99、全体総量 10、差 0.01（丸めのため。正確な値では一致）");
        assertThat(content).doesNotContain("- comment：表示上の合計");
    }

    @Test
    void noRoundingNoteWhenDisplayAddsUp() {
        String content = render(sharedTen(List.of("F1", "F2"), List.of("F1", "F2"), new LineCounts(10, 0, 0)));

        assertThat(content).doesNotContain("注記：");
    }

    @Test
    void featuresAreInLexicographicOrderWithBreakdownAndEveryBucket() {
        String content =
                render(sharedTen(List.of("B_FEATURE"), List.of("B_FEATURE", "A_FEATURE"), new LineCounts(10, 0, 0)));

        assertThat(content.indexOf("| A_FEATURE |")).isLessThan(content.indexOf("| B_FEATURE |"));
        // u5：暗黙の紐づけと到達したメソッドの数の列を足した。PLATFORM は「基盤・共通枠」の節の合計の行、ほかの3つは枠の節に出る
        assertThat(content).contains("| B_FEATURE | 10.00 | 0.00 | 0.00 | 10.00 | 0.00 | 0.00 | 1 |");
        assertThat(content).contains("直接到達（code）", "按分で受け取った分（code）", "暗黙の紐づけ（code）");
        assertThat(content)
                .contains(
                        "| 合計 | 0.00 | 0.00 | 0.00 |",
                        "| 未到達（UNREACHED） |",
                        "| 未帰属（UNATTRIBUTED） |",
                        "| 解析不可（UNPARSED） |");
    }

    @Test
    void doesNotOverwrite() throws IOException {
        // u5：jsonl・json・csv は CompositeReportWriter が書くようになったので、形式を断る確かめは外した。上書きしないことだけを確かめる
        // （実行のディレクトリに同じ名前のファイルがあるのはツールの不具合なので、内部の誤り。security-design.md 3）
        AllocationResult result =
                AllocationEngine.create().allocate(sharedTen(List.of("F1"), List.of("F1"), new LineCounts(10, 0, 0)));
        Files.writeString(temp.resolve("report.md"), "keep");

        assertThatThrownBy(() -> writer.write(model(result), Language.JA, temp))
                .isInstanceOf(FsaInternalException.class);
        assertThat(temp.resolve("report.md")).hasContent("keep");
    }
}
