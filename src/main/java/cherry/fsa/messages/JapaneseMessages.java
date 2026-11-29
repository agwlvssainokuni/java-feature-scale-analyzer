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

import java.text.MessageFormat;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * 日本語の文言（u1 で作り、u5 で6節の文言などを足した）。英語は EnglishMessages、言語の選択と欠けたときの切り替えは DefaultMessages。
 *
 * <p>数値の引数は桁区切りを付けずにそのまま埋める。
 */
final class JapaneseMessages implements Messages {

    private static final Map<MessageKey, String> TEXTS = createTexts();

    private static Map<MessageKey, String> createTexts() {
        Map<MessageKey, String> texts = new EnumMap<>(MessageKey.class);
        texts.put(MessageKey.PROGRESS_MEASURE, "①規模計測が終わりました（ファイル {0} 件、メソッド {1} 件）");
        texts.put(MessageKey.PROGRESS_REACH, "②到達解析が終わりました（機能 {0} 件、呼び出し箇所 {1} 件）");
        texts.put(MessageKey.PROGRESS_ALLOCATE, "③按分と出力が終わりました（総量の整合 {0}）");
        texts.put(MessageKey.SUMMARY, "要約：総量の整合 {0}、未解決の呼び出し {1} 件、解析不可のファイル {2} 件、出力先 {3}");
        texts.put(
                MessageKey.SUMMARY_SINGLE_MODULE_NO_BUILD_FILE,
                "モジュール：ビルド定義（pom.xml・settings.gradle(.kts)）がないため、ルート直下を1つのモジュールとして扱いました。");
        texts.put(MessageKey.SUMMARY_SINGLE_MODULE_NO_SUBMODULES, "モジュール：ビルド定義にサブモジュールがないため、ルート直下を1つのモジュールとして扱いました。");
        texts.put(MessageKey.SUGGEST_PROGRESS_STRUCTURE, "構造の解析が終わりました（ファイル {0} 件、メソッド {1} 件）");
        texts.put(
                MessageKey.SUGGEST_CANDIDATES,
                "候補：リクエストマッピング {0} 件、イベントリスナー {1} 件、定期実行 {2} 件、CommandLineRunner・ApplicationRunner {3} 件（合計 {4} 件）");
        texts.put(MessageKey.SUGGEST_NO_CANDIDATES, "候補なし：エントリポイントの候補が見つかりませんでした。空のひな形を出力します。");
        texts.put(MessageKey.SUGGEST_UNPARSED, "解析できなかったファイルが {0} 件あります（そのファイルの候補は拾えません）。");
        texts.put(MessageKey.SUGGEST_WROTE, "ひな形を書きました：{0}（機能 ID と説明は仮の値です。直してから analyze に渡してください）");
        texts.put(
                MessageKey.WARNING_ENTRYPOINT_NOT_FOUND,
                "警告：機能 {0} の起点 {1} に当てはまるメソッドがありません（ほかの起点の解析は続けます）。入れ子の型は $ で区切って書きます（例：cherry.app.Outer$Inner#run）。");
        texts.put(MessageKey.ERROR_INPUT, "入力の誤り：{0}");
        texts.put(MessageKey.ERROR_INPUT_FILE, "  ファイル：{0}");
        texts.put(MessageKey.ERROR_INPUT_LINE, "  行：{0}");
        texts.put(MessageKey.ERROR_INPUT_ITEM, "  項目：{0}");
        texts.put(MessageKey.ERROR_INPUT_FIX, "  直し方：{0}");
        texts.put(MessageKey.ERROR_INPUT_OMITTED, "ほかに {0} 件の入力の誤りがあります（最初の 20 件を表示しました）。");
        texts.put(MessageKey.ERROR_INTERNAL, "内部エラー：{0}（詳しい情報は --verbose を付けて実行すると標準エラーに出ます）");
        texts.put(MessageKey.ERROR_MISSING_OPTION, "必須の引数がありません：{0}");
        texts.put(MessageKey.ERROR_UNKNOWN_ARGUMENT, "知らない引数です：{0}");
        texts.put(MessageKey.ERROR_ARGUMENT, "引数に誤りがあります：{0}");
        texts.put(
                MessageKey.ERROR_ARGUMENT_FIX,
                "  直し方：使い方を fsa <サブコマンド> --help で確かめてください（サブコマンドは analyze・suggest-entrypoints・report）。");
        texts.put(
                MessageKey.ERROR_SUBCOMMAND_REQUIRED,
                "サブコマンドがありません。使えるサブコマンドは analyze・suggest-entrypoints・report です（例：fsa analyze --project-root <対象ルート> --entrypoints <定義>。使い方は fsa --help）。");
        texts.put(MessageKey.REPORT_TITLE, "# 機能別のコード規模");
        texts.put(MessageKey.REPORT_RUN_ID, "- 実行ID：{0}");
        texts.put(MessageKey.REPORT_RULESET_VERSION, "- ルールのバージョン：{0}");
        texts.put(MessageKey.REPORT_TOOL_VERSION, "- ツールの版：{0}");
        texts.put(MessageKey.REPORT_STARTED_AT, "- 開始時刻（UTC）：{0}");
        texts.put(MessageKey.REPORT_ALLOCATION_MODE, "- 按分方式：{0}");
        texts.put(MessageKey.REPORT_DIAGNOSTICS, "- 診断：未解決の呼び出し {0} 件、解析不可のファイル {1} 件");
        texts.put(MessageKey.REPORT_RECONCILIATION_HEADING, "## 総量の整合");
        texts.put(
                MessageKey.REPORT_RECONCILIATION_TABLE_HEADER,
                "| 区分 | 全体総量 | 行き先の合計 | 差 | 判定 |\n|---|---:|---:|---:|---|");
        texts.put(MessageKey.REPORT_RECONCILIATION_OVERALL, "総合の判定：{0}（各機能の合計 ＋ 4つの枠 ＝ 全体総量 を、丸める前の正確な値で確かめています）");
        texts.put(MessageKey.REPORT_FEATURES_HEADING, "## 機能別の規模");
        texts.put(
                MessageKey.REPORT_FEATURES_TABLE_HEADER,
                "| 機能 | code | comment | blank | 直接到達（code） | 按分で受け取った分（code） | 暗黙の紐づけ（code） | 到達したメソッド |\n|---|---:|---:|---:|---:|---:|---:|---:|");
        texts.put(MessageKey.REPORT_FEATURES_EMPTY, "機能の定義がありません。");
        texts.put(MessageKey.REPORT_BUCKETS_TABLE_HEADER, "| 枠 | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_BUCKET_PLATFORM, "基盤（PLATFORM）");
        texts.put(MessageKey.REPORT_BUCKET_UNREACHED, "未到達（UNREACHED）");
        texts.put(MessageKey.REPORT_BUCKET_UNATTRIBUTED, "未帰属（UNATTRIBUTED）");
        texts.put(MessageKey.REPORT_BUCKET_UNPARSED, "解析不可（UNPARSED）");
        texts.put(
                MessageKey.REPORT_ROUNDING_NOTE,
                "注記：表示は小数第2位で四捨五入しています。丸めのため、表示上の合計が全体総量と次のとおり違います（正確な値での整合の判定には影響しません）。");
        texts.put(MessageKey.REPORT_ROUNDING_NOTE_ITEM, "- {0}：表示上の合計 {1}、全体総量 {2}、差 {3}（丸めのため。正確な値では一致）");
        texts.put(MessageKey.REPORT_SOURCE_RUN_ID, "- 元の実行ID：{0}");
        texts.put(
                MessageKey.REPORT_RECONCILIATION_DESCRIPTION,
                "各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量 が成り立つかを、code・comment・blank のそれぞれで確かめます。");
        texts.put(MessageKey.REPORT_TARGETS_HEADING, "### 行き先ごとの合計（正確な値）");
        texts.put(MessageKey.REPORT_TARGETS_TABLE_HEADER, "| 行き先 | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_TARGET_FEATURE, "機能 {0}");
        texts.put(
                MessageKey.REPORT_FEATURES_DESCRIPTION,
                "内訳は、直接到達（その機能だけが到達したメソッドの行）・按分で受け取った分（複数の機能で分けた行と、メソッド外の行）・暗黙の紐づけ（クラス単位で紐づけたメソッドの行）で、3つの和は機能の規模と等しくなります。表示は小数第2位で四捨五入しています。");
        texts.put(MessageKey.REPORT_PLATFORM_HEADING, "## 基盤・共通枠");
        texts.put(
                MessageKey.REPORT_PLATFORM_DESCRIPTION,
                "基盤コード定義に当てはまった行で、機能には按分していません。規則ごとの行数です（1つの行は、定義に書いた順で最初に当てはまった規則に数えます。ファイル単位の規則を先に見ます）。");
        texts.put(MessageKey.REPORT_PLATFORM_TABLE_HEADER, "| 規則 | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_PLATFORM_TOTAL, "合計");
        texts.put(MessageKey.REPORT_PLATFORM_EMPTY, "基盤コード定義の規則がありません。");
        texts.put(MessageKey.REPORT_BUCKETS_HEADING, "## 未到達・未帰属・解析不可の枠");
        texts.put(
                MessageKey.REPORT_BUCKETS_DESCRIPTION,
                "未到達はどの機能も到達しないメソッドとそのファイルのメソッド外の行、未帰属はどのメソッドにも型にも属さない行（ファイル末尾のコメントなど）、解析不可は構文を解析できなかったファイルのすべての行です。");
        texts.put(MessageKey.REPORT_REVIEW_HEADING, "## 要確認");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_HEADING, "### 未解決の呼び出し");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_NONE, "未解決の呼び出しはありません。");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_COUNTS_HEADER, "| 理由 | 件数 |\n|---|---:|");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_REASON_HEADING, "#### {0}（{1} 件）");
        texts.put(MessageKey.REPORT_REVIEW_UNRESOLVED_TABLE_HEADER, "| ファイル | 行 | 呼び出し元 | 式 |\n|---|---:|---|---|");
        texts.put(
                MessageKey.REPORT_REVIEW_UNRESOLVED_MORE, "ほかに {0} 件あります。すべては intermediate/unresolved.jsonl を見てください。");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_HEADING, "### 解析できなかったファイル");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_NONE, "解析できなかったファイルはありません。");
        texts.put(MessageKey.REPORT_REVIEW_UNPARSED_TABLE_HEADER, "| ファイル | 理由 |\n|---|---|");
        texts.put(MessageKey.REPORT_METHOD_HEADING, "## 算出方法");
        texts.put(
                MessageKey.REPORT_METHOD_MEASUREMENT,
                "- 計測の規則：行は cloc と同じ決まりで code・comment・blank に分け、メソッドの中・メソッド外・未帰属に分けて数えました。");
        texts.put(MessageKey.REPORT_METHOD_ALLOCATION_EQUAL_REACH, "- 按分の方式：EQUAL_REACH（メソッドの行を、到達した機能の数で均等に分けました）");
        texts.put(
                MessageKey.REPORT_METHOD_ALLOCATION_CALL_COUNT,
                "- 按分の方式：CALL_COUNT（メソッドの行を、機能ごとの呼び出し回数の比で分けました。起点と暗黙の紐づけは回数に 1 を足します）");
        texts.put(MessageKey.REPORT_METHOD_RULESET, "- ルールのバージョン：{0}");
        texts.put(MessageKey.REPORT_METHOD_SOURCE_RUN, "- 元の実行ID：{0}（この結果は、元の実行の中間データから按分と出力だけをやり直したものです）");
        texts.put(
                MessageKey.REPORT_METHOD_CSV_GUARDED, "- csv：表計算ソフトで式として動かないよう、=・+・-・@・タブ・CR で始まる文字列の値の先頭に '' を付けました。");
        texts.put(MessageKey.REPORT_METHOD_CSV_NOT_GUARDED, "- csv：先頭に '' を付けた値はありません。");
        texts.put(MessageKey.REPORT_METHOD_SETTINGS_HEADING, "### 使った設定");
        texts.put(MessageKey.REPORT_METHOD_SETTINGS_TABLE_HEADER, "| 設定 | 値 | 出どころ |\n|---|---|---|");
        texts.put(MessageKey.SUMMARY_NG_DIFF, "NG（差 code {0}、comment {1}、blank {2}）");
        texts.put(
                MessageKey.ERROR_UNKNOWN_SUBCOMMAND,
                "知らないサブコマンドです：{0}。使えるサブコマンドは analyze・suggest-entrypoints・report です（使い方は fsa --help で確かめてください）。");
        texts.put(MessageKey.ERROR_RUN_DIRECTORY_KEPT, "途中まで書いた実行のディレクトリを残しました：{0}");
        return Collections.unmodifiableMap(texts);
    }

    @Override
    public String text(MessageKey key, Language language, Object... args) {
        if (language != Language.JA) {
            throw new IllegalStateException("language not supported in u1: " + language);
        }
        String pattern = TEXTS.get(key);
        if (pattern == null) {
            throw new IllegalStateException("no message for key " + key);
        }
        Object[] values = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            values[i] = args[i] instanceof Number || args[i] == null ? String.valueOf(args[i]) : args[i];
        }
        return new MessageFormat(pattern, Locale.JAPANESE).format(values);
    }

    /** 文言のある鍵（テストで全鍵を確かめるため）。 */
    static boolean hasText(MessageKey key) {
        return TEXTS.containsKey(key);
    }
}
