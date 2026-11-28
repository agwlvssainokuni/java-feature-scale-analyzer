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
 * 解決できなかった呼び出し（持ち主：CallGraphBuilder。BR6.2）。到達には使わない。
 *
 * @param callSiteId {@code <relativePath>:<line>:<column>}（一意）
 * @param caller 呼び出し元
 * @param expressionText 呼び出しの式
 * @param reason 理由
 * @param relativePath ファイル
 * @param line 行（1 から）
 */
public record UnresolvedCall(
        String callSiteId,
        MethodSignature caller,
        String expressionText,
        Reason reason,
        String relativePath,
        int line) {

    /** 解決できなかった理由。 */
    public enum Reason {
        /** 呼び出し先がソースにない（外部ライブラリなど）。 */
        NOT_IN_SOURCE,
        /** u1 が扱わない書き方（ラムダ・無名クラス・メソッド参照の中、インターフェースや親クラス経由など）。 */
        NOT_SUPPORTED_YET,
        /** 候補が複数ある。 */
        AMBIGUOUS
    }

    public UnresolvedCall {
        Objects.requireNonNull(callSiteId, "callSiteId");
        Objects.requireNonNull(caller, "caller");
        Objects.requireNonNull(expressionText, "expressionText");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(relativePath, "relativePath");
        if (line < 1) {
            throw new IllegalArgumentException("line must be 1 or more: " + line);
        }
    }
}
