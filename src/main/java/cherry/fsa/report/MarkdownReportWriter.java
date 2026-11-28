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
import cherry.fsa.core.Bucket;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.MessageKey;
import cherry.fsa.messages.Messages;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * md のレポート（BR9.2・BR9.3）。改行は LF、文字コードは UTF-8。表示は小数第2位で四捨五入し、丸めで表示上の合計が全体総量とずれたら差を注記する。
 */
final class MarkdownReportWriter implements ReportWriter {

    private static final Logger LOG = LoggerFactory.getLogger(MarkdownReportWriter.class);

    /** レポートのファイル名。 */
    static final String REPORT_FILE = "report.md";

    private static final int DISPLAY_SCALE = 2;

    private final Messages messages;

    MarkdownReportWriter(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory) {
        for (Format format : formats) {
            if (format != Format.MD) {
                throw new FsaInternalException("format " + format + " is not supported until u5");
            }
        }
        if (!formats.contains(Format.MD)) {
            return List.of();
        }
        String content = render(model, language);
        Path file = runDirectory.resolve(REPORT_FILE);
        try {
            Files.writeString(file, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new FsaInputException(
                    file, null, "--output-dir", "レポートを書けません（" + e + "）。", "書き込みのできるディレクトリを --output-dir に指定してください。", e);
        }
        LOG.debug("wrote {}", file);
        return List.of(file);
    }

    /** レポートの内容を作る。 */
    String render(ReportModel model, Language language) {
        AllocationResult result = model.allocation();
        List<String> lines = new ArrayList<>();
        lines.add(t(language, MessageKey.REPORT_TITLE));
        lines.add("");
        lines.add(t(language, MessageKey.REPORT_RUN_ID, model.runId()));
        lines.add(t(language, MessageKey.REPORT_RULESET_VERSION, model.rulesetVersion()));
        lines.add(t(language, MessageKey.REPORT_TOOL_VERSION, model.toolVersion()));
        lines.add(t(language, MessageKey.REPORT_STARTED_AT, model.startedAt().toString()));
        lines.add(t(
                language,
                MessageKey.REPORT_ALLOCATION_MODE,
                result.allocationMode().name()));
        lines.add(t(
                language,
                MessageKey.REPORT_DIAGNOSTICS,
                model.count(DiagnosticKind.CALL_UNRESOLVED),
                model.count(DiagnosticKind.PARSE_FAILED)));
        lines.add("");

        // 節1：総量の整合
        lines.add(t(language, MessageKey.REPORT_RECONCILIATION_HEADING));
        lines.add("");
        lines.add(t(language, MessageKey.REPORT_RECONCILIATION_TABLE_HEADER));
        FractionalCounts grand = FractionalCounts.of(result.grandTotals());
        FractionalCounts targets = result.sumOfTargets();
        FractionalCounts diff = result.reconciliation().diff();
        for (Category category : Category.values()) {
            Fraction d = category.of(diff);
            lines.add("| " + category.label + " | " + category.of(grand) + " | " + display(category.of(targets)) + " | "
                    + d + " | " + (d.isZero() ? "OK" : "NG") + " |");
        }
        lines.add("");
        lines.add(t(
                language,
                MessageKey.REPORT_RECONCILIATION_OVERALL,
                result.reconciliation().status().name()));
        lines.add("");

        // 節2：機能別の規模
        lines.add(t(language, MessageKey.REPORT_FEATURES_HEADING));
        lines.add("");
        if (result.perFeature().isEmpty()) {
            lines.add(t(language, MessageKey.REPORT_FEATURES_EMPTY));
        } else {
            lines.add(t(language, MessageKey.REPORT_FEATURES_TABLE_HEADER));
            for (Map.Entry<String, FeatureTotals> entry : result.perFeature().entrySet()) {
                FeatureTotals totals = entry.getValue();
                lines.add("| " + entry.getKey() + " | " + display(totals.total().code()) + " | "
                        + display(totals.total().comment()) + " | "
                        + display(totals.total().blank()) + " | "
                        + display(totals.direct().code()) + " | "
                        + display(totals.allocated().code()) + " |");
            }
        }
        lines.add("");
        lines.add(t(language, MessageKey.REPORT_BUCKETS_TABLE_HEADER));
        for (Bucket bucket : Bucket.values()) {
            FractionalCounts counts = result.buckets().get(bucket);
            lines.add("| " + t(language, bucketKey(bucket)) + " | " + display(counts.code()) + " | "
                    + display(counts.comment()) + " | " + display(counts.blank()) + " |");
        }

        // BR9.3：丸めで表示上の合計が全体総量とずれたら注記する
        List<String> notes = new ArrayList<>();
        for (Category category : Category.values()) {
            BigDecimal shown = BigDecimal.ZERO;
            for (FeatureTotals totals : result.perFeature().values()) {
                shown = shown.add(round(category.of(totals.total())));
            }
            for (FractionalCounts counts : result.buckets().values()) {
                shown = shown.add(round(category.of(counts)));
            }
            BigDecimal exact = round(category.of(grand));
            if (shown.compareTo(exact) != 0) {
                notes.add(t(
                        language,
                        MessageKey.REPORT_ROUNDING_NOTE_ITEM,
                        category.label,
                        shown.toPlainString(),
                        exact.toPlainString(),
                        shown.subtract(exact).toPlainString()));
            }
        }
        if (!notes.isEmpty()) {
            lines.add("");
            lines.add(t(language, MessageKey.REPORT_ROUNDING_NOTE));
            lines.addAll(notes);
        }
        return String.join("\n", lines) + "\n";
    }

    private String t(Language language, MessageKey key, Object... args) {
        return messages.text(key, language, args);
    }

    private static MessageKey bucketKey(Bucket bucket) {
        return switch (bucket) {
            case PLATFORM -> MessageKey.REPORT_BUCKET_PLATFORM;
            case UNREACHED -> MessageKey.REPORT_BUCKET_UNREACHED;
            case UNATTRIBUTED -> MessageKey.REPORT_BUCKET_UNATTRIBUTED;
            case UNPARSED -> MessageKey.REPORT_BUCKET_UNPARSED;
        };
    }

    private static BigDecimal round(Fraction value) {
        return value.toBigDecimal(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    private static String display(Fraction value) {
        return round(value).toPlainString();
    }

    private enum Category {
        CODE("code"),
        COMMENT("comment"),
        BLANK("blank");

        private final String label;

        Category(String label) {
            this.label = label;
        }

        Fraction of(FractionalCounts counts) {
            return switch (this) {
                case CODE -> counts.code();
                case COMMENT -> counts.comment();
                case BLANK -> counts.blank();
            };
        }
    }
}
