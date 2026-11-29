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

import cherry.fsa.core.MethodSignature;
import java.util.Objects;

/**
 * 呼び出し箇所（持ち主：CallGraphBuilder。BR6.1）。
 *
 * @param callSiteId {@code <relativePath>:<line>:<column>}（一意）
 * @param caller 呼び出し元
 * @param callee 呼び出し先
 * @param relativePath ファイル
 * @param line 行（1 から）
 * @param column 列（1 から）
 * @param dispatchTargetCount その式の呼び出し先の数（1 以上。同じ呼び出し箇所の行の数と同じ。上書きへ広げなければ 1。抽象メソッドの宣言への辺を含む）
 */
public record CallSite(
        String callSiteId,
        MethodSignature caller,
        MethodSignature callee,
        String relativePath,
        int line,
        int column,
        int dispatchTargetCount) {

    public CallSite {
        Objects.requireNonNull(callSiteId, "callSiteId");
        Objects.requireNonNull(caller, "caller");
        Objects.requireNonNull(callee, "callee");
        Objects.requireNonNull(relativePath, "relativePath");
        if (line < 1 || column < 1 || dispatchTargetCount < 1) {
            throw new IllegalArgumentException("invalid call site position or target count: " + callSiteId);
        }
    }

    /**
     * 呼び出し箇所の ID を作る。
     *
     * @param relativePath ファイル
     * @param line 行
     * @param column 列
     * @return {@code <relativePath>:<line>:<column>}
     */
    public static String idOf(String relativePath, int line, int column) {
        return relativePath + ":" + line + ":" + column;
    }
}
