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
 * 解決できなかった呼び出し（持ち主：CallGraphBuilder。BR6.1・BR6.2）。到達には使わない。
 *
 * @param callSiteId {@code <relativePath>:<line>:<column>}（(callSiteId, caller) で一意。BR2.1）
 * @param caller 呼び出し元
 * @param expressionText 呼び出しの式（DisplayText で加工したもの。NFR10.7）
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

    /** 解決できなかった理由（BR6.1）。 */
    public enum Reason {
        /** 受け手や引数の型がソースにも JDK にも依存 JAR にもない（依存 JAR の指定がないときの外部ライブラリなど）。 */
        NOT_IN_SOURCE,
        /** まだ扱わない書き方（u3 の後に残るものは 0 件を目指す）。 */
        NOT_SUPPORTED_YET,
        /** 候補が複数ある（同じ FQCN の型がソースに複数ある、オーバーロードを1つに決められないなど）。 */
        AMBIGUOUS,
        /** 受け手の型が分からない（u3 で追加）。 */
        RECEIVER_UNKNOWN,
        /** 上書きへ広げた結果、本体のある呼び出し先が1つもない（u3 で追加、BR4.3）。 */
        NO_IMPLEMENTATION,
        /** リフレクションなどの動的な呼び出し（u3 で追加、BR6.2）。 */
        DYNAMIC,
        /** 型の解決の部品が例外を投げ、自前の解決でも決まらない（u3 で追加）。 */
        RESOLVER_ERROR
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
