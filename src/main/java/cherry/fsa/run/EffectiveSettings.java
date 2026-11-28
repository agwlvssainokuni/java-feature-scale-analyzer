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
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * 1回の実行で実際に使った設定（持ち主：Cli。RunStore の入力の型のため、このパッケージに置く）。
 *
 * <p>u1 は analyze の主要な引数だけを持つ。
 *
 * @param command サブコマンド
 * @param projectRoot 対象ルート
 * @param entrypointsPath エントリポイント定義
 * @param outputDir 出力先
 * @param allocationMode 按分方式（u1 は EQUAL_REACH に固定）
 * @param rulesetVersion ルールのバージョン（u1 は "1.0" に固定）
 * @param reportLanguage レポートの言語（u1 は "ja" に固定）
 * @param sourceOfEachValue 各値の出どころ（項目名から、引数か既定値か）
 */
public record EffectiveSettings(
        Command command,
        Path projectRoot,
        Path entrypointsPath,
        Path outputDir,
        AllocationMode allocationMode,
        String rulesetVersion,
        String reportLanguage,
        Map<String, ValueSource> sourceOfEachValue) {

    /** サブコマンド。 */
    public enum Command {
        /** 解析する。 */
        ANALYZE
    }

    /** 値の出どころ。 */
    public enum ValueSource {
        /** コマンドの引数。 */
        ARGUMENT,
        /** 既定値。 */
        DEFAULT
    }

    public EffectiveSettings {
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(projectRoot, "projectRoot");
        Objects.requireNonNull(entrypointsPath, "entrypointsPath");
        Objects.requireNonNull(outputDir, "outputDir");
        Objects.requireNonNull(allocationMode, "allocationMode");
        Objects.requireNonNull(rulesetVersion, "rulesetVersion");
        Objects.requireNonNull(reportLanguage, "reportLanguage");
        sourceOfEachValue = Collections.unmodifiableMap(new TreeMap<>(sourceOfEachValue));
    }
}
