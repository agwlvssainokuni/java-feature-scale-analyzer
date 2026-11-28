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

import java.util.Objects;

/**
 * 型（持ち主：StructureAnalyzer）。u1 では呼び出しの解決に使う最小の情報だけを持つ。
 *
 * @param fqcn 型の FQCN（入れ子は {@code $} で区切る。一意）
 * @param relativePath 宣言したファイル
 */
public record TypeUnit(String fqcn, String relativePath) {

    public TypeUnit {
        Objects.requireNonNull(fqcn, "fqcn");
        Objects.requireNonNull(relativePath, "relativePath");
    }
}
