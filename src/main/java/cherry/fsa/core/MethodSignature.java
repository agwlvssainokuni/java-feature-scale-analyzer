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
package cherry.fsa.core;

import java.util.List;
import java.util.Objects;

/**
 * メソッドの正規形（FR1.7、BR1.1）。
 *
 * <p>{@link #text()} は {@code declaringType#name(parameterTypes をカンマでつなぐ、空白なし)}。等しさと並び順は text で決まる。
 *
 * @param declaringType 宣言した型の FQCN（入れ子の型は {@code $} で区切る）
 * @param name メソッドの名前（コンストラクタは {@code <init>}）
 * @param parameterTypes 型引数を消した引数の型の FQCN（可変長引数は配列）
 */
public record MethodSignature(String declaringType, String name, List<String> parameterTypes)
        implements Comparable<MethodSignature> {

    /** コンストラクタの名前。 */
    public static final String CONSTRUCTOR_NAME = "<init>";

    public MethodSignature {
        requireToken(declaringType, "declaringType");
        requireToken(name, "name");
        parameterTypes = List.copyOf(Objects.requireNonNull(parameterTypes, "parameterTypes"));
        for (String type : parameterTypes) {
            requireToken(type, "parameterTypes");
        }
    }

    /**
     * 正規形の文字列を返す。
     *
     * @return {@code declaringType#name(type1,type2)}
     */
    public String text() {
        return declaringType + "#" + name + "(" + String.join(",", parameterTypes) + ")";
    }

    /**
     * コンストラクタかどうか。
     *
     * @return コンストラクタなら true
     */
    public boolean isConstructor() {
        return CONSTRUCTOR_NAME.equals(name);
    }

    @Override
    public int compareTo(MethodSignature other) {
        return text().compareTo(other.text());
    }

    @Override
    public String toString() {
        return text();
    }

    static void requireToken(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isEmpty() || value.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException(field + " must be non-empty and contain no whitespace: '" + value + "'");
        }
    }
}
