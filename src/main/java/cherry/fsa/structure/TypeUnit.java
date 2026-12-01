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

import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 型（持ち主：StructureAnalyzer。BR6.4）。
 *
 * <p>最上位の型・名前付きの入れ子の型・enum 定数の本体を記録する。ローカルクラスと無名クラスは記録しない。
 *
 * @param fqcn 型の FQCN（入れ子は {@code $} で区切る。enum 定数の本体は {@code enum の FQCN $ 定数名}。実行の中で一意。重なれば BR6.5 で区別する）
 * @param relativePath 宣言したファイル
 * @param kind 型の種類
 * @param annotations アノテーションの FQCN（書かれた順。BR6.2 で解決）
 * @param supertypes 親の型（extends・implements）の FQCN（書かれた順。型引数を消す）
 * @param isInterface インターフェースかアノテーション型なら true
 * @param isSpringComponent Spring のコンポーネントの印（標準または独自）が付いていれば true（BR6.3）
 * @param enclosingType 入れ子の型なら外側の型の FQCN（最上位の型は null）
 */
public record TypeUnit(
        String fqcn,
        String relativePath,
        Kind kind,
        List<String> annotations,
        List<String> supertypes,
        boolean isInterface,
        boolean isSpringComponent,
        @Nullable String enclosingType) {

    /** 型の種類。 */
    public enum Kind {
        /** クラス。 */
        CLASS,
        /** インターフェース。 */
        INTERFACE,
        /** enum。 */
        ENUM,
        /** record。 */
        RECORD,
        /** アノテーション型。 */
        ANNOTATION,
        /** enum 定数の本体。 */
        ENUM_CONSTANT_BODY
    }

    public TypeUnit {
        Objects.requireNonNull(fqcn, "fqcn");
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(kind, "kind");
        annotations = List.copyOf(annotations);
        supertypes = List.copyOf(supertypes);
    }
}
