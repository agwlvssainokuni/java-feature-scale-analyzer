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

/** 呼び出し箇所の記録（C3、BR6.1・BR6.2）。 */
public interface CallGraphBuilder {

    /**
     * 解析できたファイルの各メソッドの本体から、呼び出し箇所と未解決の呼び出しを記録する。
     *
     * @param structure 構造の解析の結果
     * @param classpath 依存 JAR の場所（u1 では常に空）
     * @return コールグラフ
     */
    CallGraph build(StructureResult structure, ClasspathSpec classpath);

    /**
     * 同じモジュールのソースだけで解決する既定の実装を作る。
     *
     * @return コールグラフの部品
     */
    static CallGraphBuilder create() {
        return new SourceOnlyCallGraphBuilder();
    }
}
