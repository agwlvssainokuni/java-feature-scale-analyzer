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
package cherry.fsa.core;

/** 続けられる問題の種類（C7）。 */
public enum DiagnosticKind {
    /** 構文を解析できなかった。 */
    PARSE_FAILED,
    /** 文字コードが正しくない（u2）。 */
    ENCODING_INVALID,
    /** 呼び出し先を決められなかった。 */
    CALL_UNRESOLVED,
    /** エントリポイントの指定に当てはまるメソッドがない。 */
    ENTRYPOINT_NOT_FOUND,
    /** 文言が欠けていて別の言語にした（u5）。 */
    MESSAGE_FALLBACK,
    /** 均等割りに切り替えた（u5）。 */
    EQUAL_SPLIT_FALLBACK,
    /** 対象ルートの外を指す記号リンク、または循環する記号リンクを辿らなかった（NFR5.6）。 */
    SYMLINK_SKIPPED,
    /** シグネチャか型の FQCN が重なったので、後のものを区別した（u2、BR6.5。C7 への互換のある追加）。 */
    DUPLICATE_SIGNATURE
}
