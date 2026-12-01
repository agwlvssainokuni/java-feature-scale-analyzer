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
import cherry.fsa.core.InputProblem;
import cherry.fsa.definition.DocumentNode.ArrayNode;
import cherry.fsa.definition.DocumentNode.Field;
import cherry.fsa.definition.DocumentNode.ObjectNode;
import cherry.fsa.definition.DocumentNode.ScalarNode;
import cherry.fsa.definition.DocumentNode.ScalarType;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 木を項目の表に照らして確かめ、誤りを集める道具（security-design.md 2 の段3）。エントリポイント定義と基盤コード定義で共通に使う。
 *
 * <p>誤りの文に入れる入力の値は {@link DisplayText#quote(String)} を通す（NFR10.7）。
 */
final class TreeChecks {

    private static final Pattern SCHEMA_VERSION = Pattern.compile("1(\\.[0-9]+)*");

    private final Path file;
    private final List<InputProblem> problems;

    /**
     * 確かめの道具を作る。
     *
     * @param file 読んだファイル
     * @param problems 誤りを足す並び（段1・段2の誤りが入っていてよい）
     */
    public TreeChecks(Path file, List<InputProblem> problems) {
        this.file = Objects.requireNonNull(file, "file");
        this.problems = Objects.requireNonNull(problems, "problems");
    }

    /**
     * 誤りを足す。
     *
     * @param line 行（なければ null）
     * @param item 項目の位置（なければ null）
     * @param reason 理由
     * @param fix 直し方
     */
    public void problem(@Nullable Integer line, @Nullable String item, String reason, String fix) {
        problems.add(new InputProblem(file, line, item == null ? null : DisplayText.quote(item), reason, fix));
    }

    /**
     * 集めた誤りを、行の順に並べて返す（行のないものは先に）。
     *
     * @param problems 誤り
     * @return 並べた誤り
     */
    public static List<InputProblem> sortedByLine(List<InputProblem> problems) {
        List<InputProblem> sorted = new ArrayList<>(problems);
        sorted.sort(Comparator.comparingInt(p -> p.line() == null ? 0 : p.line()));
        return sorted;
    }

    /**
     * 項目の位置をつなぐ。
     *
     * @param parent 親の位置（ルートは空の文字列）
     * @param name 名前
     * @return 位置
     */
    public static String path(String parent, String name) {
        return parent.isEmpty() ? name : parent + "." + name;
    }

    /**
     * 対応表であることを確かめる。
     *
     * @param node 節
     * @param item 項目の位置
     * @param expected どう書くかの説明（直し方に使う）
     * @return 対応表（違えば誤りを足して null）
     */
    public @Nullable ObjectNode object(DocumentNode node, String item, String expected) {
        if (node instanceof ObjectNode object) {
            return object;
        }
        problem(node.line(), item, DisplayText.quote(item) + " が対応表（キー: 値）ではありません。", expected);
        return null;
    }

    /**
     * 並びであることを確かめる。
     *
     * @param node 節
     * @param item 項目の位置
     * @param expected どう書くかの説明
     * @return 並び（違えば誤りを足して null）
     */
    public @Nullable ArrayNode array(DocumentNode node, String item, String expected) {
        if (node instanceof ArrayNode array) {
            return array;
        }
        problem(node.line(), item, DisplayText.quote(item) + " が並び（- の並び、または [...]）ではありません。", expected);
        return null;
    }

    /**
     * 文字列であることを確かめる。
     *
     * @param field 項目
     * @param item 項目の位置
     * @param expected どう書くかの説明
     * @return 文字列（違えば誤りを足して null）
     */
    public @Nullable String string(Field field, String item, String expected) {
        if (field.value() instanceof ScalarNode scalar && scalar.type() == ScalarType.STRING) {
            return scalar.text();
        }
        problem(field.line(), item, DisplayText.quote(item) + " が文字列ではありません。", expected);
        return null;
    }

    /**
     * 値がない（YAML の空の値・null）かどうか。
     *
     * @param field 項目
     * @return 値がなければ true
     */
    public static boolean isNull(Field field) {
        return field.value() instanceof ScalarNode scalar && scalar.type() == ScalarType.NULL;
    }

    /**
     * 知らない項目を誤りにする（書き間違いに気づけるように）。
     *
     * @param object 対応表
     * @param parent 親の位置
     * @param allowed 書ける項目
     */
    public void unknownKeys(ObjectNode object, String parent, List<String> allowed) {
        Set<String> names = Set.copyOf(allowed);
        for (Field field : object.fields()) {
            if (!names.contains(field.name())) {
                problem(
                        field.line(),
                        path(parent, field.name()),
                        "知らない項目「" + DisplayText.quote(field.name()) + "」があります。",
                        "書ける項目は " + String.join("・", allowed) + " です。書き間違いを確かめてください。");
            }
        }
    }

    /**
     * schemaVersion を確かめる（省略時 "1.0"、1.x 以外は誤り）。
     *
     * @param object ルートの対応表
     */
    public void schemaVersion(ObjectNode object) {
        object.field("schemaVersion").ifPresent(field -> {
            String text = field.value() instanceof ScalarNode scalar
                            && (scalar.type() == ScalarType.STRING || scalar.type() == ScalarType.NUMBER)
                    ? scalar.text()
                    : null;
            if (text == null || !SCHEMA_VERSION.matcher(text).matches()) {
                problem(
                        field.line(),
                        "schemaVersion",
                        "schemaVersion「" + DisplayText.quote(text == null ? "" : text) + "」は、このツールが読める 1.x ではありません。",
                        "schemaVersion を \"1.0\" にするか、省いてください。");
            }
        });
    }
}
