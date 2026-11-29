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
package cherry.fsa.run;

import cherry.fsa.core.AllocationMode;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * 1回の実行で実際に使った設定（持ち主：Cli。RunStore の入力の型のため、このパッケージに置く。u4 の entities.md、E5 の settings）。
 *
 * <p>u4 で E1・E4 のすべてのキーに広げた（u1 の項目の名前と意味は変えない）。パスは絶対パスに解いたもの（BR5.2）。
 *
 * @param command サブコマンド
 * @param projectRoot 対象ルート（analyze と suggest-entrypoints では必須。ほかは null でよい）
 * @param entrypointsPath エントリポイント定義（analyze では必須。ほかは null でよい）
 * @param outputDir 出力先
 * @param allocationMode 按分方式
 * @param rulesetVersion ルールのバージョン
 * @param reportLanguage レポートの言語（{@code ja} か {@code en}）
 * @param sourceOfEachValue 各値の出どころ（E4 のキーから、引数・設定ファイル・既定値・元の実行のどれか。BR5.1、u5 の BR6.3）
 * @param platformPath 基盤コード定義（なければ null）
 * @param configPath 設定ファイル（なければ null）
 * @param formats 出力の形式（{@code jsonl}・{@code json}・{@code csv}・{@code md} の1つ以上。重複は1つにまとめ、書かれた順）
 * @param includeTests テストコードを含めるか
 * @param modules 対象のモジュールの名前（空ならすべて）
 * @param excludeModules 外すモジュールの名前
 * @param exclude 指定した除外の glob（既定の除外は ProjectScanner が足す）
 * @param classpath 依存 JAR の並び（ディレクトリを展開した後。BR5.5）
 */
public record EffectiveSettings(
        Command command,
        Path projectRoot,
        Path entrypointsPath,
        Path outputDir,
        AllocationMode allocationMode,
        String rulesetVersion,
        String reportLanguage,
        Map<String, ValueSource> sourceOfEachValue,
        Path platformPath,
        Path configPath,
        Set<String> formats,
        boolean includeTests,
        List<String> modules,
        List<String> excludeModules,
        List<String> exclude,
        List<Path> classpath) {

    /** 既定の出力の形式（E1）。 */
    public static final Set<String> DEFAULT_FORMATS =
            Collections.unmodifiableSet(new LinkedHashSet<>(List.of("jsonl", "csv", "md")));

    /** サブコマンド。 */
    public enum Command {
        /** 解析する。 */
        ANALYZE,
        /** 中間データからレポートを作り直す（u5）。 */
        REPORT,
        /** エントリポイントの候補を出す（u6）。 */
        SUGGEST_ENTRYPOINTS
    }

    /** 値の出どころ。 */
    public enum ValueSource {
        /** コマンドの引数。 */
        ARGUMENT,
        /** 設定ファイル（u4）。 */
        CONFIG,
        /** 既定値。 */
        DEFAULT,
        /** report で、元の実行の値を引き継いだ（u5、BR6.3。互換のある追加）。 */
        SOURCE_RUN
    }

    public EffectiveSettings {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(outputDir, "outputDir");
        Objects.requireNonNull(allocationMode, "allocationMode");
        Objects.requireNonNull(rulesetVersion, "rulesetVersion");
        Objects.requireNonNull(reportLanguage, "reportLanguage");
        sourceOfEachValue = Collections.unmodifiableMap(new TreeMap<>(sourceOfEachValue));
        formats = Collections.unmodifiableSet(new LinkedHashSet<>(formats));
        modules = List.copyOf(modules);
        excludeModules = List.copyOf(excludeModules);
        exclude = List.copyOf(exclude);
        classpath = List.copyOf(classpath);
    }

    /**
     * u1 との互換の形で作る（u4 で足した項目は既定値）。
     *
     * @param command サブコマンド
     * @param projectRoot 対象ルート
     * @param entrypointsPath エントリポイント定義
     * @param outputDir 出力先
     * @param allocationMode 按分方式
     * @param rulesetVersion ルールのバージョン
     * @param reportLanguage レポートの言語
     * @param sourceOfEachValue 各値の出どころ
     */
    public EffectiveSettings(
            Command command,
            Path projectRoot,
            Path entrypointsPath,
            Path outputDir,
            AllocationMode allocationMode,
            String rulesetVersion,
            String reportLanguage,
            Map<String, ValueSource> sourceOfEachValue) {
        this(
                command,
                projectRoot,
                entrypointsPath,
                outputDir,
                allocationMode,
                rulesetVersion,
                reportLanguage,
                sourceOfEachValue,
                null,
                null,
                DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }
}
