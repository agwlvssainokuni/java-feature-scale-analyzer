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
package cherry.fsa.messages;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * 英語の文言（u5、BR10.1）。日本語の {@link JapaneseMessages} と同じ鍵と、同じ引数の並びを持つ。
 *
 * <p>文言は {@link java.text.MessageFormat} の形で書く（単一引用符は 2 つ重ねて書く）。
 */
final class EnglishMessages {

    /** 鍵ごとの英語の文言。 */
    static final Map<MessageKey, String> TEXTS = createTexts();

    private EnglishMessages() {}

    private static Map<MessageKey, String> createTexts() {
        Map<MessageKey, String> texts = new EnumMap<>(MessageKey.class);
        texts.put(MessageKey.PROGRESS_MEASURE, "(1) Size measurement finished ({0} files, {1} methods)");
        texts.put(MessageKey.PROGRESS_REACH, "(2) Reachability analysis finished ({0} features, {1} call sites)");
        texts.put(MessageKey.PROGRESS_ALLOCATE, "(3) Allocation and output finished (reconciliation {0})");
        texts.put(
                MessageKey.SUMMARY,
                "Summary: reconciliation {0}, unresolved calls {1}, unparsed files {2}, output {3}");
        texts.put(
                MessageKey.SUMMARY_SINGLE_MODULE_NO_BUILD_FILE,
                "Modules: there is no build definition (pom.xml or settings.gradle(.kts)), so the root was treated as a single module.");
        texts.put(
                MessageKey.SUMMARY_SINGLE_MODULE_NO_SUBMODULES,
                "Modules: the build definition has no submodules, so the root was treated as a single module.");
        texts.put(MessageKey.SUGGEST_PROGRESS_STRUCTURE, "Structure analysis finished ({0} files, {1} methods)");
        texts.put(
                MessageKey.SUGGEST_CANDIDATES,
                "Candidates: {0} request mappings, {1} event listeners, {2} scheduled methods, {3} CommandLineRunner/ApplicationRunner ({4} in total)");
        texts.put(
                MessageKey.SUGGEST_NO_CANDIDATES,
                "No candidates: no entry point candidates were found. An empty template is written.");
        texts.put(MessageKey.SUGGEST_UNPARSED, "{0} files could not be parsed (their candidates are not picked up).");
        texts.put(
                MessageKey.SUGGEST_WROTE,
                "Template written: {0} (feature IDs and descriptions are placeholders; edit them before passing the file to analyze)");
        texts.put(
                MessageKey.WARNING_ENTRYPOINT_NOT_FOUND,
                "Warning: no method matches entry point {1} of feature {0} (the other entry points are still analyzed). Write nested types with $ (for example cherry.app.Outer$Inner#run).");
        texts.put(MessageKey.ERROR_INPUT, "Input error: {0}");
        texts.put(MessageKey.ERROR_INPUT_FILE, "  File: {0}");
        texts.put(MessageKey.ERROR_INPUT_LINE, "  Line: {0}");
        texts.put(MessageKey.ERROR_INPUT_ITEM, "  Item: {0}");
        texts.put(MessageKey.ERROR_INPUT_FIX, "  Fix: {0}");
        texts.put(MessageKey.ERROR_INPUT_OMITTED, "{0} more input errors (the first 20 were shown).");
        texts.put(
                MessageKey.ERROR_INTERNAL, "Internal error: {0} (run with --verbose to see details on standard error)");
        texts.put(MessageKey.ERROR_MISSING_OPTION, "Missing required option: {0}");
        texts.put(MessageKey.ERROR_UNKNOWN_ARGUMENT, "Unknown argument: {0}");
        texts.put(MessageKey.ERROR_ARGUMENT, "Invalid argument: {0}");
        texts.put(
                MessageKey.ERROR_ARGUMENT_FIX,
                "  Fix: see fsa <subcommand> --help (subcommands: analyze, suggest-entrypoints, report).");
        texts.put(
                MessageKey.ERROR_SUBCOMMAND_REQUIRED,
                "No subcommand. Available subcommands: analyze, suggest-entrypoints, report (for example fsa analyze --project-root <root> --entrypoints <definition>; see fsa --help).");
        texts.put(MessageKey.REPORT_TITLE, "# Code size by feature");
        texts.put(MessageKey.REPORT_RUN_ID, "- Run ID: {0}");
        texts.put(MessageKey.REPORT_RULESET_VERSION, "- Ruleset version: {0}");
        texts.put(MessageKey.REPORT_TOOL_VERSION, "- Tool version: {0}");
        texts.put(MessageKey.REPORT_STARTED_AT, "- Started at (UTC): {0}");
        texts.put(MessageKey.REPORT_ALLOCATION_MODE, "- Allocation mode: {0}");
        texts.put(MessageKey.REPORT_DIAGNOSTICS, "- Diagnostics: {0} unresolved calls, {1} unparsed files");
        texts.put(MessageKey.REPORT_RECONCILIATION_HEADING, "## Reconciliation");
        texts.put(
                MessageKey.REPORT_RECONCILIATION_TABLE_HEADER,
                "| Line class | Total | Sum of targets | Difference | Result |\n|---|---:|---:|---:|---|");
        texts.put(
                MessageKey.REPORT_RECONCILIATION_OVERALL,
                "Overall result: {0} (checked with exact values before rounding: sum of features + 4 buckets = total)");
        texts.put(MessageKey.REPORT_FEATURES_HEADING, "## Size by feature");
        texts.put(
                MessageKey.REPORT_FEATURES_TABLE_HEADER,
                "| Feature | code | comment | blank | Direct (code) | Allocated (code) | Implicit (code) | Reached methods |\n|---|---:|---:|---:|---:|---:|---:|---:|");
        texts.put(MessageKey.REPORT_FEATURES_EMPTY, "No features are defined.");
        texts.put(MessageKey.REPORT_BUCKETS_TABLE_HEADER, "| Bucket | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_BUCKET_PLATFORM, "Platform (PLATFORM)");
        texts.put(MessageKey.REPORT_BUCKET_UNREACHED, "Unreached (UNREACHED)");
        texts.put(MessageKey.REPORT_BUCKET_UNATTRIBUTED, "Unattributed (UNATTRIBUTED)");
        texts.put(MessageKey.REPORT_BUCKET_UNPARSED, "Unparsed (UNPARSED)");
        texts.put(
                MessageKey.REPORT_ROUNDING_NOTE,
                "Note: values are shown rounded half up to two decimal places. Because of rounding, the displayed sum differs from the total as follows (the reconciliation with exact values is not affected).");
        texts.put(
                MessageKey.REPORT_ROUNDING_NOTE_ITEM,
                "- {0}: displayed sum {1}, total {2}, difference {3} (due to rounding; the exact values match)");
        texts.put(MessageKey.REPORT_SOURCE_RUN_ID, "- Source run ID: {0}");
        texts.put(
                MessageKey.REPORT_RECONCILIATION_DESCRIPTION,
                "Checks, for code, comment and blank separately, that the sum of features + the platform bucket + the unreached, unattributed and unparsed buckets equals the total.");
        texts.put(MessageKey.REPORT_TARGETS_HEADING, "### Sum of each target (exact values)");
        texts.put(MessageKey.REPORT_TARGETS_TABLE_HEADER, "| Target | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_TARGET_FEATURE, "Feature {0}");
        texts.put(
                MessageKey.REPORT_FEATURES_DESCRIPTION,
                "The breakdown is direct (lines of methods reached only by that feature), allocated (lines split among several features and lines outside methods) and implicit (lines of methods linked at class level); the three add up to the size of the feature. Values are rounded half up to two decimal places.");
        texts.put(MessageKey.REPORT_PLATFORM_HEADING, "## Platform and common code");
        texts.put(
                MessageKey.REPORT_PLATFORM_DESCRIPTION,
                "Lines that match the platform code definition; they are not allocated to features. Lines per rule (each line counts for the first matching rule in the order written in the definition; file rules are checked first).");
        texts.put(MessageKey.REPORT_PLATFORM_TABLE_HEADER, "| Rule | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_PLATFORM_TOTAL, "Total");
        texts.put(MessageKey.REPORT_PLATFORM_EMPTY, "The platform code definition has no rules.");
        texts.put(MessageKey.REPORT_BUCKETS_HEADING, "## Unreached, unattributed and unparsed");
        texts.put(
                MessageKey.REPORT_BUCKETS_DESCRIPTION,
                "Unreached: methods that no feature reaches and the share of their file outside methods. Unattributed: lines that belong to no method or type (such as comments at the end of a file). Unparsed: every line of a file whose syntax could not be parsed.");
        texts.put(MessageKey.REPORT_REVIEW_HEADING, "## Items to review");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_HEADING, "### Unresolved calls");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_NONE, "There are no unresolved calls.");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_COUNTS_HEADER, "| Reason | Count |\n|---|---:|");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_REASON_HEADING, "#### {0} ({1})");
        texts.put(
                MessageKey.REPORT_REVIEW_UNRESOLVED_TABLE_HEADER,
                "| File | Line | Caller | Expression |\n|---|---:|---|---|");
        texts.put(
                MessageKey.REPORT_REVIEW_UNRESOLVED_MORE,
                "{0} more. See intermediate/unresolved.jsonl for all of them.");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_HEADING, "### Files that could not be parsed");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_NONE, "Every file was parsed.");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_TABLE_HEADER, "| File | Reason |\n|---|---|");
        texts.put(MessageKey.REPORT_METHOD_HEADING, "## Method");
        texts.put(
                MessageKey.REPORT_METHOD_MEASUREMENT,
                "- Measurement: lines are classified into code, comment and blank with the same rules as cloc, and counted inside methods, outside methods and unattributed.");
        texts.put(
                MessageKey.REPORT_METHOD_ALLOCATION_EQUAL_REACH,
                "- Allocation mode: EQUAL_REACH (the lines of a method are split equally among the features that reach it)");
        texts.put(
                MessageKey.REPORT_METHOD_ALLOCATION_CALL_COUNT,
                "- Allocation mode: CALL_COUNT (the lines of a method are split by the number of calls from each feature; entry points and implicit links add 1)");
        texts.put(MessageKey.REPORT_METHOD_RULESET, "- Ruleset version: {0}");
        texts.put(
                MessageKey.REPORT_METHOD_SOURCE_RUN,
                "- Source run ID: {0} (this result redid only the allocation and the output from the intermediate data of that run)");
        texts.put(
                MessageKey.REPORT_METHOD_CSV_GUARDED,
                "- csv: a '' was added in front of text values starting with =, +, -, @, tab or CR so that spreadsheets do not run them as formulas.");
        texts.put(MessageKey.REPORT_METHOD_CSV_NOT_GUARDED, "- csv: no value needed a leading ''.");
        texts.put(MessageKey.REPORT_METHOD_SETTINGS_HEADING, "### Settings used");
        texts.put(MessageKey.REPORT_METHOD_SETTINGS_TABLE_HEADER, "| Setting | Value | Source |\n|---|---|---|");
        texts.put(MessageKey.SUMMARY_NG_DIFF, "NG (difference code {0}, comment {1}, blank {2})");
        texts.put(
                MessageKey.ERROR_UNKNOWN_SUBCOMMAND,
                "Unknown subcommand: {0}. Available subcommands are analyze, suggest-entrypoints and report (see fsa --help).");
        texts.put(MessageKey.ERROR_RUN_DIRECTORY_KEPT, "The partly written run directory was kept: {0}");
        return Collections.unmodifiableMap(texts);
    }
}
