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
 * 日本語の文言（u1）。英語と、欠けたときの切り替え（MESSAGE_FALLBACK）は u5。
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
        texts.put(MessageKey.ERROR_ARGUMENT_FIX, "  直し方：使い方を fsa analyze --help で確かめてください。");
        texts.put(
                MessageKey.ERROR_SUBCOMMAND_REQUIRED,
                "サブコマンドがありません。fsa analyze --project-root <対象ルート> --entrypoints <定義> の形で実行してください。");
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
                "| 機能 | code | comment | blank | 直接到達（code） | 按分で受け取った分（code） |\n|---|---:|---:|---:|---:|---:|");
        texts.put(MessageKey.REPORT_FEATURES_EMPTY, "機能の定義がありません。");
        texts.put(MessageKey.REPORT_BUCKETS_TABLE_HEADER, "| 機能以外の枠 | code | comment | blank |\n|---|---:|---:|---:|");
        texts.put(MessageKey.REPORT_BUCKET_PLATFORM, "基盤（PLATFORM）");
        texts.put(MessageKey.REPORT_BUCKET_UNREACHED, "未到達（UNREACHED）");
        texts.put(MessageKey.REPORT_BUCKET_UNATTRIBUTED, "未帰属（UNATTRIBUTED）");
        texts.put(MessageKey.REPORT_BUCKET_UNPARSED, "解析不可（UNPARSED）");
        texts.put(
                MessageKey.REPORT_ROUNDING_NOTE,
                "注記：表示は小数第2位で四捨五入しています。丸めのため、表示上の合計が全体総量と次のとおり違います（正確な値での整合の判定には影響しません）。");
        texts.put(MessageKey.REPORT_ROUNDING_NOTE_ITEM, "- {0}：表示上の合計 {1}、全体総量 {2}、表示上の差 {3}");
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
