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
import cherry.fsa.allocation.FeatureTotals;
import cherry.fsa.allocation.Reconciliation.DisplayRoundingNote;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineClass;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import cherry.fsa.report.ReportModel.SettingLine;
import cherry.fsa.report.ReportModel.UnparsedFile;
import cherry.fsa.report.ReportModel.UnresolvedSample;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * md のレポート（BR8.3、FR5.5）。6節：総量の整合、機能別の規模（内訳つき）、基盤・共通枠、未到達・未帰属・解析不可の枠、要確認、算出方法。
 *
 * <p>見出しと説明文は Messages から --lang の言語で取り、数値は言語によらず同じ。値は {@link MarkdownText} で加工する。改行は LF、文字コードは UTF-8。
 */
final class MarkdownReportWriter {

    private static final Logger LOG = LoggerFactory.getLogger(MarkdownReportWriter.class);

    /** レポートのファイル名。 */
    static final String REPORT_FILE = "report.md";

    private final Messages messages;

    MarkdownReportWriter(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * report.md を書く（実行のディレクトリの直下。上書きしない）。
     *
     * @param model レポートの入力
     * @param language 言語
     * @param runDirectory 実行のディレクトリ
     * @return 書いたファイル
     */
    Path write(ReportModel model, Language language, Path runDirectory) {
        String content = render(model, language);
        Path file = runDirectory.resolve(REPORT_FILE);
        try {
            Files.writeString(file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        } catch (FileAlreadyExistsException e) {
            throw new FsaInternalException("a file already exists in the run directory: " + file, e);
        } catch (IOException e) {
            throw new FsaInternalException("cannot write " + file + ": " + e, e);
        }
        LOG.debug("wrote {}", file);
        return file;
    }

    /** レポートの内容を作る。 */
    String render(ReportModel model, Language language) {
        Lines out = new Lines(language);
        AllocationResult result = model.allocation();
        out.add(MessageKey.REPORT_TITLE);
        out.blank();
        out.add(MessageKey.REPORT_RUN_ID, MarkdownText.cell(model.runId()));
        if (model.sourceRunId() != null) {
            out.add(MessageKey.REPORT_SOURCE_RUN_ID, MarkdownText.cell(model.sourceRunId()));
        }
        out.add(MessageKey.REPORT_RULESET_VERSION, MarkdownText.cell(model.rulesetVersion()));
        out.add(MessageKey.REPORT_TOOL_VERSION, MarkdownText.cell(model.toolVersion()));
        out.add(MessageKey.REPORT_STARTED_AT, model.startedAt().toString());
        out.add(MessageKey.REPORT_ALLOCATION_MODE, result.allocationMode().name());
        out.add(
                MessageKey.REPORT_DIAGNOSTICS,
                model.count(DiagnosticKind.CALL_UNRESOLVED),
                model.count(DiagnosticKind.PARSE_FAILED));
        out.blank();

        reconciliation(out, result);
        features(out, result);
        platform(out, result);
        buckets(out, result);
        review(out, model);
        method(out, model);
        return String.join("\n", out.lines) + "\n";
    }

    // ---- 節1：総量の整合（BR4.1〜BR4.3） ----

    private void reconciliation(Lines out, AllocationResult result) {
        out.add(MessageKey.REPORT_RECONCILIATION_HEADING);
        out.blank();
        out.add(MessageKey.REPORT_RECONCILIATION_DESCRIPTION);
        out.blank();
        out.add(MessageKey.REPORT_RECONCILIATION_TABLE_HEADER);
        FractionalCounts grand = FractionalCounts.of(result.grandTotals());
        FractionalCounts targets = result.sumOfTargets();
        FractionalCounts diff = result.reconciliation().diff();
        for (LineClass lineClass : LineClass.values()) {
            Fraction d = of(diff, lineClass);
            out.raw("| " + label(lineClass) + " | " + of(grand, lineClass) + " | " + display(of(targets, lineClass))
                    + " | " + d + " | " + (d.isZero() ? "OK" : "NG") + " |");
        }
        out.blank();
        out.add(
                MessageKey.REPORT_RECONCILIATION_OVERALL,
                result.reconciliation().status().name());
        if (!result.reconciliation().isOk()) {
            // BR4.3：NG のときは、行き先ごとの合計（正確な値）を出す
            out.blank();
            out.add(MessageKey.REPORT_TARGETS_HEADING);
            out.blank();
            out.add(MessageKey.REPORT_TARGETS_TABLE_HEADER);
            for (Map.Entry<String, FeatureTotals> entry : result.perFeature().entrySet()) {
                FractionalCounts c = entry.getValue().total();
                out.raw("| " + out.text(MessageKey.REPORT_TARGET_FEATURE, MarkdownText.cell(entry.getKey())) + " | "
                        + c.code() + " | " + c.comment() + " | " + c.blank() + " |");
            }
            for (Map.Entry<Bucket, FractionalCounts> entry :
                    ReportRows.buckets(result).entrySet()) {
                FractionalCounts c = entry.getValue();
                out.raw("| " + out.text(bucketKey(entry.getKey())) + " | " + c.code() + " | " + c.comment() + " | "
                        + c.blank() + " |");
            }
        }
        List<DisplayRoundingNote> notes = result.reconciliation().displayRoundingNotes();
        if (!notes.isEmpty()) {
            // BR4.2：丸めで表示上の合計が全体総量と合わないときは、その旨と差を注記する
            out.blank();
            out.add(MessageKey.REPORT_ROUNDING_NOTE);
            for (DisplayRoundingNote note : notes) {
                out.add(
                        MessageKey.REPORT_ROUNDING_NOTE_ITEM,
                        label(note.lineClass()),
                        note.displayedSum().toPlainString(),
                        String.valueOf(note.total()),
                        note.diff().toPlainString());
            }
        }
        out.blank();
    }

    // ---- 節2：機能別の規模（BR5.1） ----

    private void features(Lines out, AllocationResult result) {
        out.add(MessageKey.REPORT_FEATURES_HEADING);
        out.blank();
        if (result.perFeature().isEmpty()) {
            out.add(MessageKey.REPORT_FEATURES_EMPTY);
            out.blank();
            return;
        }
        out.add(MessageKey.REPORT_FEATURES_DESCRIPTION);
        out.blank();
        out.add(MessageKey.REPORT_FEATURES_TABLE_HEADER);
        for (FeatureTotals totals : result.perFeature().values()) {
            out.raw("| " + MarkdownText.cell(totals.featureId()) + " | "
                    + display(totals.total().code()) + " | "
                    + display(totals.total().comment()) + " | "
                    + display(totals.total().blank()) + " | "
                    + display(totals.direct().code()) + " | "
                    + display(totals.allocated().code()) + " | "
                    + display(totals.implicit().code()) + " | " + totals.reachedMethodCount() + " |");
        }
        out.blank();
    }

    // ---- 節3：基盤・共通枠（規則ごと） ----

    private void platform(Lines out, AllocationResult result) {
        out.add(MessageKey.REPORT_PLATFORM_HEADING);
        out.blank();
        out.add(MessageKey.REPORT_PLATFORM_DESCRIPTION);
        out.blank();
        if (result.platformByRule().isEmpty()) {
            out.add(MessageKey.REPORT_PLATFORM_EMPTY);
            out.blank();
        }
        out.add(MessageKey.REPORT_PLATFORM_TABLE_HEADER);
        for (Map.Entry<String, FractionalCounts> entry : result.platformByRule().entrySet()) {
            out.raw(countsRow(MarkdownText.cell(entry.getKey()), entry.getValue()));
        }
        // 按分の結果は4つの枠をすべて持つ（AllocationResult のコンストラクタが確かめる）
        out.raw(countsRow(
                out.text(MessageKey.REPORT_PLATFORM_TOTAL),
                Objects.requireNonNull(result.buckets().get(Bucket.PLATFORM))));
        out.blank();
    }

    // ---- 節4：未到達・未帰属・解析不可の枠 ----

    private void buckets(Lines out, AllocationResult result) {
        out.add(MessageKey.REPORT_BUCKETS_HEADING);
        out.blank();
        out.add(MessageKey.REPORT_BUCKETS_DESCRIPTION);
        out.blank();
        out.add(MessageKey.REPORT_BUCKETS_TABLE_HEADER);
        for (Bucket bucket : List.of(Bucket.UNREACHED, Bucket.UNATTRIBUTED, Bucket.UNPARSED)) {
            out.raw(countsRow(
                    out.text(bucketKey(bucket)),
                    Objects.requireNonNull(result.buckets().get(bucket))));
        }
        out.blank();
    }

    // ---- 節5：要確認（Q3） ----

    private void review(Lines out, ReportModel model) {
        out.add(MessageKey.REPORT_REVIEW_HEADING);
        out.blank();
        out.add(MessageKey.REPORT_REVIEW_UNRESOLVED_HEADING);
        out.blank();
        if (model.unresolvedCountsByReason().isEmpty()) {
            out.add(MessageKey.REPORT_REVIEW_UNRESOLVED_NONE);
            out.blank();
        } else {
            out.add(MessageKey.REPORT_REVIEW_UNRESOLVED_COUNTS_HEADER);
            for (Map.Entry<String, Integer> entry :
                    model.unresolvedCountsByReason().entrySet()) {
                out.raw("| " + MarkdownText.cell(entry.getKey()) + " | " + entry.getValue() + " |");
            }
            out.blank();
            for (Map.Entry<String, Integer> entry :
                    model.unresolvedCountsByReason().entrySet()) {
                String reason = entry.getKey();
                out.add(
                        MessageKey.REPORT_REVIEW_UNRESOLVED_REASON_HEADING,
                        MarkdownText.cell(reason),
                        entry.getValue());
                out.blank();
                out.add(MessageKey.REPORT_REVIEW_UNRESOLVED_TABLE_HEADER);
                int shown = 0;
                for (UnresolvedSample sample : model.unresolvedSamples()) {
                    if (!sample.reason().equals(reason) || shown >= ReportModel.MAX_SAMPLES_PER_REASON) {
                        continue;
                    }
                    shown++;
                    out.raw("| " + MarkdownText.cell(sample.relativePath()) + " | " + sample.line() + " | "
                            + MarkdownText.cell(sample.caller()) + " | " + MarkdownText.cell(sample.expressionText())
                            + " |");
                }
                if (entry.getValue() > shown) {
                    out.blank();
                    out.add(MessageKey.REPORT_REVIEW_UNRESOLVED_MORE, entry.getValue() - shown);
                }
                out.blank();
            }
        }
        out.add(MessageKey.REPORT_REVIEW_UNPARSED_HEADING);
        out.blank();
        if (model.unparsedFiles().isEmpty()) {
            out.add(MessageKey.REPORT_REVIEW_UNPARSED_NONE);
        } else {
            out.add(MessageKey.REPORT_REVIEW_UNPARSED_TABLE_HEADER);
            for (UnparsedFile file : model.unparsedFiles()) {
                out.raw("| " + MarkdownText.cell(file.relativePath()) + " | " + MarkdownText.cell(file.reason())
                        + " |");
            }
        }
        out.blank();
    }

    // ---- 節6：算出方法 ----

    private void method(Lines out, ReportModel model) {
        out.add(MessageKey.REPORT_METHOD_HEADING);
        out.blank();
        out.add(MessageKey.REPORT_METHOD_MEASUREMENT);
        out.add(
                model.allocation().allocationMode() == AllocationMode.CALL_COUNT
                        ? MessageKey.REPORT_METHOD_ALLOCATION_CALL_COUNT
                        : MessageKey.REPORT_METHOD_ALLOCATION_EQUAL_REACH);
        out.add(MessageKey.REPORT_METHOD_RULESET, MarkdownText.cell(model.rulesetVersion()));
        if (model.sourceRunId() != null) {
            out.add(MessageKey.REPORT_METHOD_SOURCE_RUN, MarkdownText.cell(model.sourceRunId()));
        }
        out.add(
                model.csvFormulaGuarded()
                        ? MessageKey.REPORT_METHOD_CSV_GUARDED
                        : MessageKey.REPORT_METHOD_CSV_NOT_GUARDED);
        if (!model.settings().isEmpty()) {
            out.blank();
            out.add(MessageKey.REPORT_METHOD_SETTINGS_HEADING);
            out.blank();
            out.add(MessageKey.REPORT_METHOD_SETTINGS_TABLE_HEADER);
            for (SettingLine setting : model.settings()) {
                out.raw("| " + MarkdownText.cell(setting.key()) + " | " + MarkdownText.cell(setting.value()) + " | "
                        + MarkdownText.cell(setting.source()) + " |");
            }
        }
    }

    // ---- 道具 ----

    /** 書いた行（言語つき）。 */
    private final class Lines {
        private final Language language;
        private final List<String> lines = new ArrayList<>();

        Lines(Language language) {
            this.language = language;
        }

        String text(MessageKey key, Object... args) {
            return messages.text(key, language, args);
        }

        void add(MessageKey key, Object... args) {
            lines.add(text(key, args));
        }

        void raw(String line) {
            lines.add(line);
        }

        void blank() {
            lines.add("");
        }
    }

    private static String countsRow(String label, FractionalCounts counts) {
        return "| " + label + " | " + display(counts.code()) + " | " + display(counts.comment()) + " | "
                + display(counts.blank()) + " |";
    }

    private static MessageKey bucketKey(Bucket bucket) {
        return switch (bucket) {
            case PLATFORM -> MessageKey.REPORT_BUCKET_PLATFORM;
            case UNREACHED -> MessageKey.REPORT_BUCKET_UNREACHED;
            case UNATTRIBUTED -> MessageKey.REPORT_BUCKET_UNATTRIBUTED;
            case UNPARSED -> MessageKey.REPORT_BUCKET_UNPARSED;
        };
    }

    private static Fraction of(FractionalCounts counts, LineClass lineClass) {
        return switch (lineClass) {
            case CODE -> counts.code();
            case COMMENT -> counts.comment();
            case BLANK -> counts.blank();
        };
    }

    private static String label(LineClass lineClass) {
        return lineClass.name().toLowerCase(Locale.ROOT);
    }

    private static String display(Fraction value) {
        return ReportRows.display(value).toPlainString();
    }
}
