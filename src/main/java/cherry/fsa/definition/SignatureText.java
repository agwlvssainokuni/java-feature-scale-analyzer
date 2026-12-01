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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSelector;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 定義ファイルに書かれたメソッドの指定を、FR1.7 の正規形として読む（BR3.4）。
 *
 * <p>「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」。正規形でないよくある書き方には、正しい書き方を直し方に示す。
 */
final class SignatureText {

    private static final Set<String> PRIMITIVES =
            Set.of("boolean", "byte", "char", "short", "int", "long", "float", "double");

    private static final String FORM = "「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」の形で書いてください"
            + "（例：cherry.app.order.OrderController#place(java.lang.String,int)）。";

    /**
     * 読んだ結果。selector か、reason と fix のどちらかを持つ。
     *
     * @param selector 読んだ指定（誤りのときは null）
     * @param reason なぜ誤りか（正しいときは null）
     * @param fix どう直すか（正しいときは null）
     */
    record Result(
            @Nullable MethodSelector selector,
            @Nullable String reason,
            @Nullable String fix) {
        boolean isValid() {
            return selector != null;
        }
    }

    private SignatureText() {}

    /**
     * メソッドの指定を読む。
     *
     * @param text 書かれた文字列
     * @return 読んだ結果
     */
    static Result parse(String text) {
        String shown = "「" + DisplayText.quote(text) + "」";
        if (text.isEmpty()) {
            return error("メソッドの指定が空です。", FORM);
        }
        if (text.codePoints().anyMatch(Character::isWhitespace)) {
            return error("メソッドの指定 " + shown + " に空白が含まれています。", "空白を入れずに書いてください。" + FORM);
        }
        String withoutConstructor = text.replace("#<init>", "#");
        if (withoutConstructor.indexOf('<') >= 0 || withoutConstructor.indexOf('>') >= 0) {
            return error(
                    "メソッドの指定 " + shown + " に型引数（<...>）が含まれています。",
                    "型引数を消して書いてください（例：java.util.List<java.lang.String> は java.util.List）。");
        }
        if (text.contains("...")) {
            return error(
                    "メソッドの指定 " + shown + " に可変長の引数（...）が含まれています。",
                    "可変長の引数は配列の [] で書いてください（例：java.lang.String... は java.lang.String[]）。");
        }
        MethodSelector selector;
        try {
            selector = MethodSelector.parse(text);
        } catch (IllegalArgumentException e) {
            return error("メソッドの指定 " + shown + " の形が正しくありません。", FORM);
        }
        if (selector.declaringType().indexOf('.') < 0) {
            return error(
                    "メソッドの指定 " + shown + " の型「" + DisplayText.quote(selector.declaringType()) + "」が FQCN ではありません。",
                    "型はパッケージを含めた FQCN で書いてください（無名のパッケージの型は指定できません）。" + FORM);
        }
        if (selector.parameterTypes() != null) {
            for (String type : selector.parameterTypes()) {
                String base = type;
                while (base.endsWith("[]")) {
                    base = base.substring(0, base.length() - 2);
                }
                if (!PRIMITIVES.contains(base) && base.indexOf('.') < 0) {
                    return error(
                            "メソッドの指定 " + shown + " の引数の型「" + DisplayText.quote(type) + "」が FQCN ではありません。",
                            "引数の型は FQCN で書いてください（例：String は java.lang.String）。基本型（int など）はそのまま書けます。");
                }
            }
        }
        return new Result(selector, null, null);
    }

    private static Result error(String reason, String fix) {
        return new Result(null, reason, fix);
    }
}
