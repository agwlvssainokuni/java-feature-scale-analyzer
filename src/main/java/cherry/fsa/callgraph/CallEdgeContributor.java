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

/**
 * 呼び出しを補う差し込み口（C3、FR3.5、BR5.1）。
 *
 * <p>{@code Stream}・{@code Optional}・Spring のテンプレートやリスナーなど、ソースから型の解決だけでは辿れない呼び出しを補うルールを、後から足すためのもの。初版の本番の構成では1つも登録しない。登録は
 * {@link CallGraphBuilder#create(List)} で行い、登録した順に呼ばれる。返した呼び出し箇所のうち、呼び出し元と呼び出し先がソースのメソッド（合成を含む）で、(callSiteId, caller,
 * callee) がまだないものだけがグラフに足される。ほかは CONTRIBUTION_IGNORED の診断にして捨てられる。
 */
public interface CallEdgeContributor {

    /**
     * 補う呼び出し箇所を返す。
     *
     * @param structure 構造の解析の結果
     * @param graph ソースから作ったグラフ（それより前に登録した部品の結果を含む）
     * @return 足す呼び出し箇所
     */
    List<CallSite> contribute(StructureResult structure, CallGraph graph);
}
