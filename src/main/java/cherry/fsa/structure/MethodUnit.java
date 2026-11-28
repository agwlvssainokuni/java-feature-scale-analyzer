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
 * @param signature シグネチャ（実行の中で一意。BR6.1・BR6.5）
 * @param declaringType 宣言した型
 * @param relativePath 宣言したファイル
 * @param startLine 構文上の範囲の最初の行（最初のアノテーション・修飾子・型引数・宣言の行。BR2.2）
 * @param endLine 構文上の範囲の最後の行（本体の閉じ括弧か、本体のない宣言の {@code ;} の行）。startLine 以上（BR2.3）
 * @param inMethod メソッド内の行数。このメソッドが持ち主の行だけを数える（BR2.3・BR3）
 * @param annotations アノテーションの FQCN（書かれた順）
 * @param implicitRole 暗黙の役割（BR4.1）
 * @param kind 宣言の種類（BR2.1）
 * @param hasBody 本体があるか（abstract・インターフェースの抽象メソッド・native・アノテーション型の要素は false）
 * @param isStatic static か（BR4.4）
 */
public record MethodUnit(
        MethodSignature signature,
        String declaringType,
        String relativePath,
        int startLine,
        int endLine,
        LineCounts inMethod,
        List<String> annotations,
        ImplicitRole implicitRole,
        Kind kind,
        boolean hasBody,
        boolean isStatic) {

    /** メソッドとして扱う宣言の種類（BR2.1）。 */
    public enum Kind {
        /** 通常のメソッド（本体のないもの、インターフェースの default / static / private を含む）。 */
        METHOD,
        /** コンストラクタ。 */
        CONSTRUCTOR,
        /** record のコンパクトコンストラクタ。 */
        COMPACT_CONSTRUCTOR,
        /** アノテーション型の要素の宣言。 */
        ANNOTATION_ELEMENT
    }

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
        Objects.requireNonNull(kind, "kind");
    }

    /**
     * u1 の形（種類・本体・static なし）で作る。テストの偽物などに使う。種類はシグネチャから決め、本体あり・static でないとする。
     *
     * @param signature シグネチャ
     * @param declaringType 宣言した型
     * @param relativePath 宣言したファイル
     * @param startLine 範囲の最初の行
     * @param endLine 範囲の最後の行
     * @param inMethod メソッド内の行数
     * @param annotations アノテーションの FQCN
     * @param implicitRole 暗黙の役割
     */
    public MethodUnit(
            MethodSignature signature,
            String declaringType,
            String relativePath,
            int startLine,
            int endLine,
            LineCounts inMethod,
            List<String> annotations,
            ImplicitRole implicitRole) {
        this(
                signature,
                declaringType,
                relativePath,
                startLine,
                endLine,
                inMethod,
                annotations,
                implicitRole,
                signature.isConstructor() ? Kind.CONSTRUCTOR : Kind.METHOD,
                true,
                false);
    }
}
