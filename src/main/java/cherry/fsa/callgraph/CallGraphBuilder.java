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
package cherry.fsa.callgraph;

import cherry.fsa.structure.StructureResult;
import java.util.List;

/** 呼び出し箇所の記録（C3、BR1〜BR6・BR9）。 */
public interface CallGraphBuilder {

    /**
     * 解析できたファイルの呼び出しの式から、呼び出し箇所・未解決の呼び出し・合成のメソッドを記録する。
     *
     * @param structure 構造の解析の結果
     * @param classpath 依存 JAR の場所（指定があるときだけ型の解決に使う。FR3.11）
     * @return コールグラフ
     */
    CallGraph build(StructureResult structure, ClasspathSpec classpath);

    /**
     * 差し込み口を登録しない既定の実装を作る（{@code create(List.of())} と同じ）。
     *
     * @return コールグラフの部品
     */
    static CallGraphBuilder create() {
        return create(List.of());
    }

    /**
     * 型の解決の部品（ソース → JDK → 依存 JAR）で呼び出し先を決める実装を作る（C3 への互換のある追加、BR5.1）。
     *
     * @param contributors 呼び出しを補う差し込み口（登録した順に呼ぶ）
     * @return コールグラフの部品
     */
    static CallGraphBuilder create(List<CallEdgeContributor> contributors) {
        return new SymbolSolverCallGraphBuilder(contributors);
    }
}
