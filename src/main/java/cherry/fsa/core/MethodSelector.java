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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 定義ファイルでのメソッドの指定（FR1.7、BR1.3）。
 *
 * <p>引数を省いた指定（{@code parameterTypes} が null）は、その名前のすべてのオーバーロードを指す。空の並びは引数なしの1つだけを指す。
 *
 * @param declaringType 宣言した型の FQCN
 * @param name メソッドの名前
 * @param parameterTypes 引数の型の並び。省いたときは null
 */
public record MethodSelector(
        String declaringType, String name, @Nullable List<String> parameterTypes) {

    public MethodSelector {
        MethodSignature.requireToken(declaringType, "declaringType");
        MethodSignature.requireToken(name, "name");
        if (parameterTypes != null) {
            parameterTypes = List.copyOf(parameterTypes);
            for (String type : parameterTypes) {
                MethodSignature.requireToken(type, "parameterTypes");
            }
        }
    }

    /**
     * 定義ファイルに書かれた文字列を読む。
     *
     * <p>{@code a.b.C#m(x.Y,int)} は引数ありの指定、{@code a.b.C#m} は引数を省いた指定。空白は認めない。
     *
     * @param text 指定の文字列
     * @return 読んだ指定
     * @throws IllegalArgumentException 形が正しくないとき
     */
    public static MethodSelector parse(String text) {
        Objects.requireNonNull(text, "text");
        int hash = text.indexOf('#');
        if (hash <= 0 || hash != text.lastIndexOf('#') || hash == text.length() - 1) {
            throw new IllegalArgumentException(
                    "expected '<declaringType>#<name>' or '<declaringType>#<name>(<types>)'");
        }
        String declaringType = text.substring(0, hash);
        String rest = text.substring(hash + 1);
        int open = rest.indexOf('(');
        if (open < 0) {
            if (rest.indexOf(')') >= 0) {
                throw new IllegalArgumentException("unbalanced parentheses");
            }
            return new MethodSelector(declaringType, rest, null);
        }
        if (open == 0 || !rest.endsWith(")") || rest.indexOf('(', open + 1) >= 0) {
            throw new IllegalArgumentException("unbalanced parentheses");
        }
        String name = rest.substring(0, open);
        String inner = rest.substring(open + 1, rest.length() - 1);
        List<String> types = new ArrayList<>();
        if (!inner.isEmpty()) {
            for (String type : inner.split(",", -1)) {
                types.add(type);
            }
        }
        return new MethodSelector(declaringType, name, types);
    }

    /**
     * 引数を省いた指定かどうか。
     *
     * @return 引数を省いていれば true
     */
    public boolean isAllOverloads() {
        return parameterTypes == null;
    }

    /**
     * シグネチャに当てはまるか（BR1.3）。
     *
     * @param signature 比べるシグネチャ
     * @return 当てはまれば true
     */
    public boolean matches(MethodSignature signature) {
        if (!declaringType.equals(signature.declaringType()) || !name.equals(signature.name())) {
            return false;
        }
        return parameterTypes == null || parameterTypes.equals(signature.parameterTypes());
    }

    /**
     * 定義ファイルでの書き方を返す。
     *
     * @return 指定の文字列
     */
    public String text() {
        return parameterTypes == null
                ? declaringType + "#" + name
                : declaringType + "#" + name + "(" + String.join(",", parameterTypes) + ")";
    }

    @Override
    public String toString() {
        return text();
    }
}
