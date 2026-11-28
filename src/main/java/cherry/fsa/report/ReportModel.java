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
import java.util.Map;
import java.util.Objects;

/**
 * レポートを書くための入力（C5 の ReportWriter.write の ReportModel。code-generation-plan.md の Assumptions）。
 *
 * @param runId 実行 ID
 * @param rulesetVersion ルールのバージョン
 * @param toolVersion ツールの版
 * @param startedAt 開始時刻（UTC）
 * @param allocation 按分の結果
 * @param diagnosticCounts 診断の種類ごとの件数
 */
public record ReportModel(
        String runId,
        String rulesetVersion,
        String toolVersion,
        Instant startedAt,
        AllocationResult allocation,
        Map<DiagnosticKind, Integer> diagnosticCounts) {

    public ReportModel {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(rulesetVersion, "rulesetVersion");
        Objects.requireNonNull(toolVersion, "toolVersion");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(allocation, "allocation");
        EnumMap<DiagnosticKind, Integer> counts = new EnumMap<>(DiagnosticKind.class);
        counts.putAll(diagnosticCounts);
        diagnosticCounts = Collections.unmodifiableMap(counts);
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
}
