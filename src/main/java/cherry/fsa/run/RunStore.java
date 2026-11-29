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

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.reach.ReachResult;
import cherry.fsa.scan.ScanResult;
import cherry.fsa.structure.StructureResult;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * 実行と中間データ（C5、E5。rules.md の BR6・BR7）。
 *
 * <p>書く順は2つに分ける（security-design.md 3）：{@link #writeIntermediate} は intermediate/ の run.json 以外のファイルを書き、最後に run.json
 * を書く（run.json の存在が「中間データが最後まで書けた」しるし）。{@link #writeDiagnostics} は③の段階の診断を diagnostics.jsonl に足す。
 */
public interface RunStore {

    /**
     * 実行 ID を作り、出力先の下に実行のディレクトリを新しく作る。既にあるディレクトリは上書きしない（BR7.1）。
     *
     * @param settings 実行の設定
     * @param sourceRunId report のときの元の実行 ID（analyze では null）
     * @return 実行
     * @throws cherry.fsa.core.FsaInputException 出力先を作れないとき
     * @throws cherry.fsa.core.FsaInternalException 作り直しの上限まで名前が重なったとき
     */
    Run createRun(EffectiveSettings settings, String sourceRunId);

    /**
     * analyze の実行を作る（元の実行 ID なし）。
     *
     * @param settings 実行の設定
     * @return 実行
     */
    default Run createRun(EffectiveSettings settings) {
        return createRun(settings, null);
    }

    /**
     * ①②の結果と基盤コード定義から中間データを書く（E5、BR7.2）。run.json は最後に書く。
     *
     * @param run 実行
     * @param scan 対象ファイルの列挙
     * @param structure 構造の解析
     * @param callGraph コールグラフ
     * @param reach 到達
     * @param features エントリポイント定義
     * @param platformRules 使った基盤コード定義（定義に書いた順。report で --platform を渡さないときに使う）
     * @param diagnostics ①②の段階の診断
     */
    void writeIntermediate(
            Run run,
            ScanResult scan,
            StructureResult structure,
            CallGraph callGraph,
            ReachResult reach,
            List<FeatureDefinition> features,
            List<PlatformRuleInput> platformRules,
            List<Diagnostic> diagnostics);

    /**
     * 契約 C5 の形で中間データを書く（基盤コード定義なし）。
     *
     * @param run 実行
     * @param scan 対象ファイルの列挙
     * @param structure 構造の解析
     * @param callGraph コールグラフ
     * @param reach 到達
     * @param features エントリポイント定義
     * @param diagnostics ①②の段階の診断
     */
    default void writeIntermediate(
            Run run,
            ScanResult scan,
            StructureResult structure,
            CallGraph callGraph,
            ReachResult reach,
            List<FeatureDefinition> features,
            List<Diagnostic> diagnostics) {
        writeIntermediate(run, scan, structure, callGraph, reach, features, List.of(), diagnostics);
    }

    /**
     * 按分の段階の診断を、その実行の diagnostics.jsonl に足す（{@link #writeIntermediate} の後に呼ぶ）。
     *
     * @param run 実行
     * @param diagnostics ③の段階の診断
     */
    void writeDiagnostics(Run run, List<Diagnostic> diagnostics);

    /**
     * 元の実行の中間データを読む（BR6.1、security-design.md 4）。按分を始める前にすべての値を確かめる。
     *
     * @param runDirectory 元の実行のディレクトリ（--run-dir）
     * @return 中間データ
     * @throws cherry.fsa.core.FsaInputException run.json がない・読めない・値が壊れているとき（最大 20 件）
     * @throws cherry.fsa.core.FsaSchemaMismatchException schemaVersion の大きい方の番号が違うとき
     */
    IntermediateData readIntermediate(Path runDirectory);

    /**
     * report の新しい実行に、元の実行の中間データを写す（BR6.1）。run.json は最後に新しく書く。
     *
     * @param run 新しい実行（sourceRunId に元の実行 ID を持つ）
     * @param source 元の実行の中間データ
     * @param platformRules この実行で使った基盤コード定義
     */
    void writeIntermediateFrom(Run run, IntermediateData source, List<PlatformRuleInput> platformRules);

    /**
     * ファイルシステムの既定の実装を作る。時刻と乱数は外から受け取る（NFR7.9）。
     *
     * @param clock 時刻
     * @param random 乱数
     * @param toolVersion ツールの版
     * @return 実行の部品
     */
    static RunStore create(Clock clock, RandomGenerator random, String toolVersion) {
        return new FileSystemRunStore(clock, random, toolVersion);
    }
}
