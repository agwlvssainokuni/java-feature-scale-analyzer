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
package cherry.fsa.definition;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 位置（行・列）を覚えた木の節（security-design.md 2 の段2）。YAML と JSON を同じ形で表す。
 *
 * <p>{@link SafeDocuments} が字句から組み立てる。決まった項目の表に照らして record にするのは、それぞれの読み込みの部品の自前のコードで、任意のクラスを作る道はない（NFR10.1）。
 */
public sealed interface DocumentNode permits DocumentNode.ObjectNode, DocumentNode.ArrayNode, DocumentNode.ScalarNode {

    /**
     * 節が始まる行。
     *
     * @return 行（1 から）
     */
    int line();

    /**
     * 節が始まる列。
     *
     * @return 列（1 から）
     */
    int column();

    /** 値の種類。 */
    enum ScalarType {
        /** 文字列。 */
        STRING,
        /** 数。 */
        NUMBER,
        /** 真偽値。 */
        BOOLEAN,
        /** 値なし（YAML の空の値・{@code null}）。 */
        NULL
    }

    /**
     * 対応表。
     *
     * @param line 行
     * @param column 列
     * @param fields 項目（書かれた順。キーは重複しない）
     */
    record ObjectNode(int line, int column, List<Field> fields) implements DocumentNode {
        public ObjectNode {
            fields = List.copyOf(fields);
        }

        /**
         * 名前で項目を探す。
         *
         * @param name 名前
         * @return 項目（なければ空）
         */
        public Optional<Field> field(String name) {
            return fields.stream().filter(f -> f.name().equals(name)).findFirst();
        }
    }

    /**
     * 対応表の1項目。
     *
     * @param name キー
     * @param line キーの行
     * @param column キーの列
     * @param value 値
     */
    record Field(String name, int line, int column, DocumentNode value) {
        public Field {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(value, "value");
        }
    }

    /**
     * 並び。
     *
     * @param line 行
     * @param column 列
     * @param items 要素（書かれた順）
     */
    record ArrayNode(int line, int column, List<DocumentNode> items) implements DocumentNode {
        public ArrayNode {
            items = List.copyOf(items);
        }
    }

    /**
     * 値。
     *
     * @param line 行
     * @param column 列
     * @param type 種類
     * @param text 書かれた値（{@code NULL} のときは空の文字列）
     */
    record ScalarNode(int line, int column, ScalarType type, String text) implements DocumentNode {
        public ScalarNode {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(text, "text");
        }
    }
}
