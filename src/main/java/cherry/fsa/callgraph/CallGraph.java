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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.MethodSignature;
import java.util.List;

/**
 * コールグラフ（C3）。
 *
 * @param callSites 呼び出し箇所（ファイル・行・列・呼び出し先の順。(callSiteId, caller, callee) で一意。BR2.1・BR9.1）
 * @param unresolved 未解決の呼び出し（ファイル・行・列の順。(callSiteId, caller) で一意）
 * @param syntheticMethods 合成のメソッド（書かれていない既定のコンストラクタと {@code <clinit>()}。シグネチャの辞書順。u3 で追加、BR3.4）
 * @param externalCallCount ソースの外（JDK・依存 JAR）に解決できた呼び出しの式の数（到達には使わない。u3 で追加、BR1.2）
 * @param diagnostics 診断（未解決の呼び出しごとに CALL_UNRESOLVED、依存 JAR の CLASSPATH_ENTRY_SKIPPED、差し込みの CONTRIBUTION_IGNORED）
 */
public record CallGraph(
        List<CallSite> callSites,
        List<UnresolvedCall> unresolved,
        List<MethodSignature> syntheticMethods,
        int externalCallCount,
        List<Diagnostic> diagnostics) {

    public CallGraph {
        callSites = List.copyOf(callSites);
        unresolved = List.copyOf(unresolved);
        syntheticMethods = List.copyOf(syntheticMethods);
        if (externalCallCount < 0) {
            throw new IllegalArgumentException("externalCallCount must not be negative: " + externalCallCount);
        }
        diagnostics = List.copyOf(diagnostics);
    }

    /**
     * u1 の形（合成のメソッドなし、外部の呼び出し 0）で作る。テストの偽物などに使う。
     *
     * @param callSites 呼び出し箇所
     * @param unresolved 未解決の呼び出し
     * @param diagnostics 診断
     */
    public CallGraph(List<CallSite> callSites, List<UnresolvedCall> unresolved, List<Diagnostic> diagnostics) {
        this(callSites, unresolved, List.of(), 0, diagnostics);
    }
}
