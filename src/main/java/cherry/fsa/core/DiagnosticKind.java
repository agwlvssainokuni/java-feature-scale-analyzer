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
    /** 文字コードが正しくない。 */
    ENCODING_INVALID,
    /** 呼び出し先を決められなかった。 */
    CALL_UNRESOLVED,
    /** エントリポイントの指定に当てはまるメソッドがない。 */
    ENTRYPOINT_NOT_FOUND,
    /** 文言が欠けていて別の言語にした。 */
    MESSAGE_FALLBACK,
    /** 均等割りに切り替えた。 */
    EQUAL_SPLIT_FALLBACK,
    /** 対象ルートの外を指す記号リンク、または循環する記号リンクを辿らなかった（NFR5.6）。 */
    SYMLINK_SKIPPED,
    /** シグネチャか型の FQCN が重なったので、後のものを区別した（BR6.5。C7 への互換のある追加）。 */
    DUPLICATE_SIGNATURE,
    /** ビルド定義に書かれたモジュールのディレクトリがない、対象ルートの外を指す（BR1.2・BR1.3。C7 への互換のある追加）。 */
    MODULE_NOT_FOUND,
    /** Gradle の settings から拾えない書き方があり、見つかったモジュールだけで続けた（BR1.3。C7 への互換のある追加）。 */
    MODULE_DETECTION_INCOMPLETE,
    /** ルート直下を1つのモジュールとして扱った（BR1.4。C7 への互換のある追加）。 */
    SINGLE_MODULE,
    /** .java を含むディレクトリを既定の除外（**&#47;build&#47;**・**&#47;target&#47;**）で外した（BR2.1。C7 への互換のある追加）。 */
    EXCLUDED_BY_DEFAULT,
    /** 依存 JAR の場所に指定したディレクトリに JAR が1つもない（BR5.5。C7 への互換のある追加）。 */
    CLASSPATH_EMPTY_DIRECTORY,
    /** 依存 JAR のディレクトリの直下の記号リンクが、指定したディレクトリの外を指すため読まなかった（NFR4.3。C7 への互換のある追加）。上限を超える・読めない依存 JAR と、読めないクラスファイルにも使う（NFR9.6・NFR9.7）。 */
    CLASSPATH_ENTRY_SKIPPED,
    /** 差し込んだ CallEdgeContributor が返した呼び出し箇所を、ソースのメソッドでない・重なるなどの理由で捨てた（BR5.1。C7 への互換のある追加）。 */
    CONTRIBUTION_IGNORED
}
