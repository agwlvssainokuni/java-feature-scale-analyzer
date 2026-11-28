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
package cherry.fsa.structure;

import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import java.util.List;
import java.util.Objects;

/**
 * メソッド（持ち主：StructureAnalyzer）。
 *
 * @param signature シグネチャ（一意）
 * @param declaringType 宣言した型
 * @param relativePath 宣言したファイル
 * @param startLine 範囲の最初の行（最初のアノテーション行。BR4.1）
 * @param endLine 範囲の最後の行（本体の閉じ括弧の行）
 * @param inMethod メソッド内の行数（BR4.2・BR4.3）
 * @param annotations アノテーションの FQCN
 * @param implicitRole 暗黙の役割（BR4.5）
 */
public record MethodUnit(
        MethodSignature signature,
        String declaringType,
        String relativePath,
        int startLine,
        int endLine,
        LineCounts inMethod,
        List<String> annotations,
        ImplicitRole implicitRole) {

    public MethodUnit {
        Objects.requireNonNull(signature, "signature");
        Objects.requireNonNull(declaringType, "declaringType");
        Objects.requireNonNull(relativePath, "relativePath");
        if (startLine < 1 || endLine < startLine) {
            throw new IllegalArgumentException("invalid method range: " + startLine + "-" + endLine);
        }
        Objects.requireNonNull(inMethod, "inMethod");
        annotations = List.copyOf(annotations);
        Objects.requireNonNull(implicitRole, "implicitRole");
    }
}
