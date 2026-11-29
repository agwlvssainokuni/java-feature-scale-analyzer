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

/** 表示とレポートの文言の鍵（BR9.4）。 */
public enum MessageKey {
    // 進み具合と要約（標準出力）
    PROGRESS_MEASURE,
    PROGRESS_REACH,
    PROGRESS_ALLOCATE,
    SUMMARY,
    // u4：ルート直下を1つのモジュールとして扱ったこと（FR1.1。要約の次の行）
    SUMMARY_SINGLE_MODULE_NO_BUILD_FILE,
    SUMMARY_SINGLE_MODULE_NO_SUBMODULES,
    // u6：suggest-entrypoints の進み具合と要約（標準出力。BR4.1・BR3.3）
    SUGGEST_PROGRESS_STRUCTURE,
    SUGGEST_CANDIDATES,
    SUGGEST_NO_CANDIDATES,
    SUGGEST_UNPARSED,
    SUGGEST_WROTE,
    // 警告とエラー（標準エラー）
    WARNING_ENTRYPOINT_NOT_FOUND,
    ERROR_INPUT,
    ERROR_INPUT_FILE,
    ERROR_INPUT_LINE,
    ERROR_INPUT_ITEM,
    ERROR_INPUT_FIX,
    // u4：20 件を超えた入力の誤りの数（BR6.1）
    ERROR_INPUT_OMITTED,
    ERROR_INTERNAL,
    ERROR_MISSING_OPTION,
    ERROR_UNKNOWN_ARGUMENT,
    ERROR_ARGUMENT,
    ERROR_ARGUMENT_FIX,
    ERROR_SUBCOMMAND_REQUIRED,
    // md のレポート
    REPORT_TITLE,
    REPORT_RUN_ID,
    REPORT_RULESET_VERSION,
    REPORT_TOOL_VERSION,
    REPORT_STARTED_AT,
    REPORT_ALLOCATION_MODE,
    REPORT_DIAGNOSTICS,
    REPORT_RECONCILIATION_HEADING,
    REPORT_RECONCILIATION_TABLE_HEADER,
    REPORT_RECONCILIATION_OVERALL,
    REPORT_FEATURES_HEADING,
    REPORT_FEATURES_TABLE_HEADER,
    REPORT_FEATURES_EMPTY,
    REPORT_BUCKETS_TABLE_HEADER,
    REPORT_BUCKET_PLATFORM,
    REPORT_BUCKET_UNREACHED,
    REPORT_BUCKET_UNATTRIBUTED,
    REPORT_BUCKET_UNPARSED,
    REPORT_ROUNDING_NOTE,
    REPORT_ROUNDING_NOTE_ITEM
}
