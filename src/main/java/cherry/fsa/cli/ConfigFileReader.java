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
package cherry.fsa.cli;

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.InputProblem;
import cherry.fsa.definition.DocumentNode;
import cherry.fsa.definition.DocumentNode.ArrayNode;
import cherry.fsa.definition.DocumentNode.Field;
import cherry.fsa.definition.DocumentNode.ObjectNode;
import cherry.fsa.definition.DocumentNode.ScalarNode;
import cherry.fsa.definition.DocumentNode.ScalarType;
import cherry.fsa.definition.SafeDocuments;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 設定ファイル（E4）を読み、キーごとの値にする（BR5.3、BR3.5）。値の意味の確かめ（按分方式の名前など）は {@link SettingsResolver} が引数と同じ決まりで行う。
 *
 * <p>定義ファイルと同じ {@link SafeDocuments} で読む（タグ・別名・重複キー・10 MB・UTF-8 などの決まりも同じ）。知らないキー・型の違う値は、行つきの誤りとして集める。
 */
final class ConfigFileReader {

    /** 設定ファイルの項目の名前（誤りの表示に使う）。 */
    static final String ITEM = "--config";

    private static final Pattern SCHEMA_VERSION = Pattern.compile("1(\\.[0-9]+)*");

    /** 値の型。 */
    enum ValueType {
        /** 文字列（パスを含む）。 */
        STRING,
        /** 文字列か数（rulesetVersion。1.0 のように引用符なしで書いてもよい）。 */
        VERSION,
        /** 真偽値。 */
        BOOLEAN,
        /** 文字列の並び。 */
        LIST
    }

    /** 書けるキーと型（E4。"--" を除いて lowerCamelCase にした E1 のオプションの名前）。 */
    static final Map<String, ValueType> KEYS = keys();

    private static Map<String, ValueType> keys() {
        Map<String, ValueType> map = new LinkedHashMap<>();
        map.put("schemaVersion", ValueType.VERSION);
        map.put("projectRoot", ValueType.STRING);
        map.put("entrypoints", ValueType.STRING);
        map.put("platform", ValueType.STRING);
        map.put("outputDir", ValueType.STRING);
        map.put("format", ValueType.LIST);
        map.put("allocation", ValueType.STRING);
        map.put("rulesetVersion", ValueType.VERSION);
        map.put("lang", ValueType.STRING);
        map.put("includeTests", ValueType.BOOLEAN);
        map.put("modules", ValueType.LIST);
        map.put("excludeModules", ValueType.LIST);
        map.put("exclude", ValueType.LIST);
        map.put("classpath", ValueType.LIST);
        return map;
    }

    /**
     * 設定ファイルの1つの値。
     *
     * @param value 値（{@link String}・{@link Boolean}・{@code List<String>} のどれか）
     * @param line キーの行
     */
    record ConfigValue(Object value, int line) {
        ConfigValue {
            Objects.requireNonNull(value, "value");
        }
    }

    /**
     * 読んだ設定ファイル。
     *
     * @param file 設定ファイル（絶対パス）
     * @param values キーごとの値（書かれたキーだけ。値が null のキーは含まない）
     * @param problems 誤り（行の順）
     */
    record Config(Path file, Map<String, ConfigValue> values, List<InputProblem> problems) {
        Config {
            Objects.requireNonNull(file, "file");
            values = Map.copyOf(values);
            problems = List.copyOf(problems);
        }
    }

    private ConfigFileReader() {}

    /**
     * 設定ファイルを読む。
     *
     * @param file 設定ファイル（絶対パス）
     * @return 値と誤り
     * @throws cherry.fsa.core.FsaInputException ファイルがない・通常のファイルでない・10 MB を超える・UTF-8 でないとき
     */
    static Config read(Path file) {
        List<InputProblem> problems = new ArrayList<>();
        Map<String, ConfigValue> values = new LinkedHashMap<>();
        Optional<SafeDocuments.Format> format =
                SafeDocuments.Format.of(file).filter(f -> f != SafeDocuments.Format.CSV);
        if (format.isEmpty()) {
            problems.add(new InputProblem(
                    file,
                    null,
                    ITEM,
                    "設定ファイルの拡張子が正しくありません。",
                    "設定ファイルは YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。"));
            return new Config(file, values, problems);
        }
        SafeDocuments.Document document = SafeDocuments.readTree(file, ITEM, format.get());
        problems.addAll(document.problems());
        DocumentNode root = document.root();
        if (root == null) {
            return new Config(file, values, problems);
        }
        if (!(root instanceof ObjectNode object)) {
            problems.add(new InputProblem(
                    file,
                    root.line(),
                    null,
                    "設定ファイルが対応表（キー: 値）ではありません。",
                    "キー: 値 の形で設定を書いてください（例：allocation: EQUAL_REACH）。"));
            return new Config(file, values, problems);
        }
        for (Field field : object.fields()) {
            readField(file, field, values, problems);
        }
        problems.sort((a, b) -> Integer.compare(lineOf(a), lineOf(b)));
        return new Config(file, values, problems);
    }

    private static int lineOf(InputProblem problem) {
        return problem.line() == null ? 0 : problem.line();
    }

    private static void readField(
            Path file, Field field, Map<String, ConfigValue> values, List<InputProblem> problems) {
        String name = field.name();
        ValueType type = KEYS.get(name);
        if (type == null) {
            problems.add(new InputProblem(
                    file,
                    field.line(),
                    DisplayText.quote(name),
                    "知らないキー「" + DisplayText.quote(name) + "」があります。",
                    "書けるキーは " + String.join("・", KEYS.keySet()) + " です。書き間違いを確かめてください。"));
            return;
        }
        DocumentNode node = field.value();
        if (node instanceof ScalarNode scalar && scalar.type() == ScalarType.NULL) {
            return;
        }
        Object value = convert(type, node);
        if (value == null) {
            problems.add(new InputProblem(file, field.line(), name, name + " の値の型が正しくありません。", expected(name, type)));
            return;
        }
        if (name.equals("schemaVersion")) {
            if (!SCHEMA_VERSION.matcher((String) value).matches()) {
                problems.add(new InputProblem(
                        file,
                        field.line(),
                        name,
                        "schemaVersion「" + DisplayText.quote((String) value) + "」は、このツールが読める 1.x ではありません。",
                        "schemaVersion を \"1.0\" にするか、省いてください。"));
            }
            return;
        }
        values.put(name, new ConfigValue(value, field.line()));
    }

    private static @Nullable Object convert(ValueType type, DocumentNode node) {
        return switch (type) {
            case STRING -> (node instanceof ScalarNode s && s.type() == ScalarType.STRING) ? s.text() : null;
            case VERSION ->
                (node instanceof ScalarNode s && (s.type() == ScalarType.STRING || s.type() == ScalarType.NUMBER))
                        ? s.text()
                        : null;
            case BOOLEAN ->
                (node instanceof ScalarNode s && s.type() == ScalarType.BOOLEAN) ? Boolean.valueOf(s.text()) : null;
            case LIST -> list(node);
        };
    }

    private static @Nullable List<String> list(DocumentNode node) {
        if (!(node instanceof ArrayNode array)) {
            return null;
        }
        List<String> items = new ArrayList<>();
        for (DocumentNode item : array.items()) {
            if (!(item instanceof ScalarNode s) || s.type() != ScalarType.STRING) {
                return null;
            }
            items.add(s.text());
        }
        return List.copyOf(items);
    }

    private static String expected(String name, ValueType type) {
        return switch (type) {
            case STRING -> name + " には文字列を書いてください。";
            case VERSION -> name + " には \"1.0\" のような文字列を書いてください。";
            case BOOLEAN -> name + " には true か false を書いてください。";
            case LIST -> name + " には文字列の並びを書いてください（例：" + name + ": [a, b]）。";
        };
    }
}
