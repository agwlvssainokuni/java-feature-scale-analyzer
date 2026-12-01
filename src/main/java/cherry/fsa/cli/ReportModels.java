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

import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.report.ReportModel;
import cherry.fsa.report.ReportModel.SettingLine;
import cherry.fsa.report.ReportModel.UnparsedFile;
import cherry.fsa.report.ReportModel.UnresolvedSample;
import cherry.fsa.run.EffectiveSettings;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import cherry.fsa.run.Run;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 実行・按分の結果・診断・要確認の値から、出力の共通の内部データ（ReportModel）を作る（BR8.1）。analyze と report で同じ作り方にする。
 */
final class ReportModels {

    /** 未解決の呼び出しの一覧の順（ファイル・行・呼び出し箇所・呼び出し元。中間データの unresolved.jsonl と同じ）。 */
    static final Comparator<UnresolvedCall> UNRESOLVED_ORDER = Comparator.comparing(UnresolvedCall::relativePath)
            .thenComparingInt(UnresolvedCall::line)
            .thenComparing(UnresolvedCall::callSiteId)
            .thenComparing(UnresolvedCall::caller);

    private ReportModels() {}

    /**
     * ReportModel を作る。
     *
     * @param run 実行
     * @param result 按分の結果
     * @param diagnostics この実行の診断（①②③）
     * @param unresolvedCounts 未解決の呼び出しの理由ごとの件数
     * @param unresolvedSamples 未解決の呼び出しの一覧（理由ごとに最初の 50 件まで。ファイル・行の順）
     * @param unparsedFiles 解析できなかったファイル
     * @return ReportModel
     */
    static ReportModel of(
            Run run,
            AllocationResult result,
            List<Diagnostic> diagnostics,
            Map<UnresolvedCall.Reason, Integer> unresolvedCounts,
            List<UnresolvedCall> unresolvedSamples,
            List<UnparsedFile> unparsedFiles) {
        Map<DiagnosticKind, Integer> counts = new EnumMap<>(DiagnosticKind.class);
        for (Diagnostic diagnostic : diagnostics) {
            counts.merge(diagnostic.kind(), 1, Integer::sum);
        }
        Map<String, Integer> byReason = new LinkedHashMap<>();
        for (UnresolvedCall.Reason reason : UnresolvedCall.Reason.values()) {
            Integer count = unresolvedCounts.get(reason);
            if (count != null && count > 0) {
                byReason.put(reason.name(), count);
            }
        }
        List<UnresolvedSample> samples = new ArrayList<>();
        for (UnresolvedCall call : unresolvedSamples) {
            samples.add(new UnresolvedSample(
                    call.reason().name(),
                    call.relativePath(),
                    call.line(),
                    call.caller().text(),
                    call.expressionText()));
        }
        return new ReportModel(
                run.runId(),
                run.rulesetVersion(),
                run.toolVersion(),
                run.startedAt(),
                result,
                counts,
                run.sourceRunId(),
                settings(run.settings()),
                byReason,
                samples,
                unparsedFiles,
                false);
    }

    /**
     * 未解決の呼び出しを、理由ごとの件数と、理由ごとに最初の 50 件の一覧にする（analyze。report は中間データを読んだときに作る）。
     *
     * @param unresolved 未解決の呼び出し（すべて）
     * @param counts 理由ごとの件数を入れる先
     * @return 一覧（ファイル・行の順）
     */
    static List<UnresolvedCall> samples(List<UnresolvedCall> unresolved, Map<UnresolvedCall.Reason, Integer> counts) {
        List<UnresolvedCall> sorted = new ArrayList<>(unresolved);
        sorted.sort(UNRESOLVED_ORDER);
        List<UnresolvedCall> samples = new ArrayList<>();
        for (UnresolvedCall call : sorted) {
            int count = counts.merge(call.reason(), 1, Integer::sum);
            if (count <= ReportModel.MAX_SAMPLES_PER_REASON) {
                samples.add(call);
            }
        }
        return samples;
    }

    /** 算出方法の節の「使った設定」（E5 の settings のキーの順。値の出どころつき）。 */
    static List<SettingLine> settings(EffectiveSettings s) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("projectRoot", path(s.projectRoot()));
        values.put("entrypoints", path(s.entrypointsPath()));
        values.put("platform", path(s.platformPath()));
        values.put("config", path(s.configPath()));
        values.put("outputDir", path(s.outputDir()));
        values.put("format", String.join(",", s.formats()));
        values.put("allocation", s.allocationMode().name());
        values.put("rulesetVersion", s.rulesetVersion());
        values.put("lang", s.reportLanguage());
        values.put("includeTests", String.valueOf(s.includeTests()));
        values.put("modules", String.join(",", s.modules()));
        values.put("excludeModules", String.join(",", s.excludeModules()));
        values.put("exclude", String.join(",", s.exclude()));
        values.put(
                "classpath",
                String.join(",", s.classpath().stream().map(Path::toString).toList()));
        List<SettingLine> lines = new ArrayList<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String key = entry.getKey();
            ValueSource source = s.sourceOfEachValue().getOrDefault(key, ValueSource.DEFAULT);
            lines.add(new SettingLine(key, entry.getValue(), sourceName(source)));
        }
        return lines;
    }

    private static String path(@Nullable Path path) {
        return path == null ? "" : path.toString();
    }

    private static String sourceName(ValueSource source) {
        return switch (source) {
            case ARGUMENT -> "argument";
            case CONFIG -> "config";
            case DEFAULT -> "default";
            case SOURCE_RUN -> "sourceRun";
        };
    }
}
