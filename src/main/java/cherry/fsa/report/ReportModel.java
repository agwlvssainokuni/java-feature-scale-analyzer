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

import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.core.DiagnosticKind;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * レポートを書くための共通の内部データ（C5 の ReportWriter.write の ReportModel。u5 の entities.md で6節の中身を持つよう広げた）。
 *
 * <p>出力の部品は CoreModel・按分・文言だけに依存するため（logical-components.md の依存の向き）、実行（Run）・未解決の呼び出し（UnresolvedCall）は、この部品の値の形に写して持つ。
 *
 * @param runId 実行 ID
 * @param rulesetVersion ルールのバージョン
 * @param toolVersion ツールの版
 * @param startedAt 開始時刻（UTC）
 * @param allocation 按分の結果
 * @param diagnosticCounts 診断の種類ごとの件数（diagnosticsSummary）
 * @param sourceRunId report のときの元の実行 ID（analyze では null）
 * @param settings 使った設定と出どころ（算出方法の節。E5 の settings のキーの順）
 * @param unresolvedCountsByReason 未解決の呼び出しの理由ごとの件数（理由の宣言の順。0 件の理由は入れない）
 * @param unresolvedSamples 未解決の呼び出しの一覧（理由ごとにファイル・行の順で最初の 50 件まで）
 * @param unparsedFiles 解析できなかったファイル（全件、相対パスの順）
 * @param csvFormulaGuarded csv で、式として動く値の先頭に {@code '} を付けたか（算出方法の節。csv を書いた後に決まる）
 */
public record ReportModel(
        String runId,
        String rulesetVersion,
        String toolVersion,
        Instant startedAt,
        AllocationResult allocation,
        Map<DiagnosticKind, Integer> diagnosticCounts,
        String sourceRunId,
        List<SettingLine> settings,
        Map<String, Integer> unresolvedCountsByReason,
        List<UnresolvedSample> unresolvedSamples,
        List<UnparsedFile> unparsedFiles,
        boolean csvFormulaGuarded) {

    /** 理由ごとに一覧に出す未解決の呼び出しの数（BR8.3、Q3）。 */
    public static final int MAX_SAMPLES_PER_REASON = 50;

    /**
     * 使った設定の1つ。
     *
     * @param key E4 のキー
     * @param value 値（表示の形。なければ空の文字列）
     * @param source 出どころ（{@code argument|config|default|sourceRun}）
     */
    public record SettingLine(String key, String value, String source) {
        public SettingLine {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
            Objects.requireNonNull(source, "source");
        }
    }

    /**
     * 未解決の呼び出しの1件。
     *
     * @param reason 理由
     * @param relativePath ファイル
     * @param line 行
     * @param caller 呼び出し元のシグネチャ
     * @param expressionText 呼び出しの式
     */
    public record UnresolvedSample(String reason, String relativePath, int line, String caller, String expressionText) {
        public UnresolvedSample {
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(relativePath, "relativePath");
            Objects.requireNonNull(caller, "caller");
            Objects.requireNonNull(expressionText, "expressionText");
        }
    }

    /**
     * 解析できなかったファイル。
     *
     * @param relativePath ファイル
     * @param reason 理由（なければ空の文字列）
     */
    public record UnparsedFile(String relativePath, String reason) {
        public UnparsedFile {
            Objects.requireNonNull(relativePath, "relativePath");
            Objects.requireNonNull(reason, "reason");
        }
    }

    public ReportModel {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(rulesetVersion, "rulesetVersion");
        Objects.requireNonNull(toolVersion, "toolVersion");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(allocation, "allocation");
        EnumMap<DiagnosticKind, Integer> counts = new EnumMap<>(DiagnosticKind.class);
        counts.putAll(diagnosticCounts);
        diagnosticCounts = Collections.unmodifiableMap(counts);
        settings = List.copyOf(settings);
        unresolvedCountsByReason = Collections.unmodifiableMap(new LinkedHashMap<>(unresolvedCountsByReason));
        unresolvedSamples = List.copyOf(unresolvedSamples);
        unparsedFiles = List.copyOf(unparsedFiles);
    }

    /**
     * u1 との互換の形で作る（u5 で足した項目は空）。
     *
     * @param runId 実行 ID
     * @param rulesetVersion ルールのバージョン
     * @param toolVersion ツールの版
     * @param startedAt 開始時刻（UTC）
     * @param allocation 按分の結果
     * @param diagnosticCounts 診断の種類ごとの件数
     */
    public ReportModel(
            String runId,
            String rulesetVersion,
            String toolVersion,
            Instant startedAt,
            AllocationResult allocation,
            Map<DiagnosticKind, Integer> diagnosticCounts) {
        this(
                runId,
                rulesetVersion,
                toolVersion,
                startedAt,
                allocation,
                diagnosticCounts,
                null,
                List.of(),
                Map.of(),
                List.of(),
                List.of(),
                false);
    }

    /**
     * 診断の件数。
     *
     * @param kind 種類
     * @return 件数（なければ 0）
     */
    public int count(DiagnosticKind kind) {
        return diagnosticCounts.getOrDefault(kind, 0);
    }

    /**
     * csv で {@code '} を付けたかだけを変えた写し。
     *
     * @param guarded 付けたか
     * @return 写し
     */
    public ReportModel withCsvFormulaGuarded(boolean guarded) {
        return new ReportModel(
                runId,
                rulesetVersion,
                toolVersion,
                startedAt,
                allocation,
                diagnosticCounts,
                sourceRunId,
                settings,
                unresolvedCountsByReason,
                unresolvedSamples,
                unparsedFiles,
                guarded);
    }
}
