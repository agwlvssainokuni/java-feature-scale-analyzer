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
package cherry.fsa.reach;

import cherry.fsa.callgraph.CallGraph;
import cherry.fsa.definition.FeatureDefinition;
import cherry.fsa.structure.StructureResult;
import java.util.List;

/** 機能ごとの到達（C3、BR7.1〜BR7.4）。 */
public interface ReachabilityAnalyzer {

    /**
     * 機能ごとに起点から呼び出し箇所を辿り、到達・種別・呼び出し回数・未到達を決める。
     *
     * @param callGraph コールグラフ
     * @param structure 構造の解析の結果
     * @param features 機能の定義
     * @return 到達の結果
     */
    ReachResult analyze(CallGraph callGraph, StructureResult structure, List<FeatureDefinition> features);

    /**
     * 幅優先で辿る既定の実装を作る。
     *
     * @return 到達の部品
     */
    static ReachabilityAnalyzer create() {
        return new BreadthFirstReachabilityAnalyzer();
    }
}
