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
import cherry.fsa.definition.DocumentNode.ArrayNode;
import cherry.fsa.definition.DocumentNode.Field;
import cherry.fsa.definition.DocumentNode.ObjectNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * エントリポイント定義の木を E2 の項目に照らして確かめ、機能の定義にする（BR3.2〜BR3.4、BR6.1）。
 *
 * <p>誤りは止まらずに集める。誤りのある機能は結果に入れない（誤りが1つでもあれば、呼び出した側が入力の誤りにする）。
 */
final class EntrypointDefinitionReader {

    /** featureId と規則の id の形（英数字・{@code _}・{@code -}、1〜64 文字）。 */
    static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private static final List<String> ROOT_KEYS = List.of("schemaVersion", "features");
    private static final List<String> FEATURE_KEYS = List.of("featureId", "description", "entrypoints");
    private static final List<String> ENTRYPOINT_KEYS = List.of("method");

    private static final String FEATURES_FORM = "features に、featureId と entrypoints（method の並び）を持つ機能を1件以上書いてください。";
    private static final String METHOD_FORM = "entrypoints には「- method: 型の FQCN#メソッド名(引数の型,...)」の形で起点を1件以上書いてください。";

    private final TreeChecks checks;

    EntrypointDefinitionReader(TreeChecks checks) {
        this.checks = checks;
    }

    /**
     * 木を読む。
     *
     * @param root ルートの節（空の文書なら null）
     * @return 機能の一覧（書かれた順。誤りのある機能は含まない）
     */
    List<FeatureDefinition> read(@Nullable DocumentNode root) {
        if (root == null) {
            checks.problem(null, "features", "エントリポイント定義が空です。", FEATURES_FORM);
            return List.of();
        }
        ObjectNode object = checks.object(root, "(ルート)", FEATURES_FORM);
        if (object == null) {
            return List.of();
        }
        checks.unknownKeys(object, "", ROOT_KEYS);
        checks.schemaVersion(object);
        Optional<Field> featuresField = object.field("features");
        if (featuresField.isEmpty()) {
            checks.problem(object.line(), "features", "features がありません。", FEATURES_FORM);
            return List.of();
        }
        ArrayNode features = checks.array(featuresField.get().value(), "features", FEATURES_FORM);
        if (features == null) {
            return List.of();
        }
        if (features.items().isEmpty()) {
            checks.problem(featuresField.get().line(), "features", "features が空です。", FEATURES_FORM);
            return List.of();
        }
        List<FeatureDefinition> result = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        for (int i = 0; i < features.items().size(); i++) {
            FeatureDefinition feature = readFeature(features.items().get(i), "features[" + i + "]", seenIds);
            if (feature != null) {
                result.add(feature);
            }
        }
        return List.copyOf(result);
    }

    private @Nullable FeatureDefinition readFeature(DocumentNode node, String item, Set<String> seenIds) {
        ObjectNode feature = checks.object(node, item, FEATURES_FORM);
        if (feature == null) {
            return null;
        }
        checks.unknownKeys(feature, item, FEATURE_KEYS);
        String featureId = readFeatureId(feature, item, seenIds);
        String description = null;
        Optional<Field> descriptionField = feature.field("description");
        if (descriptionField.isPresent() && !TreeChecks.isNull(descriptionField.get())) {
            description = checks.string(
                    descriptionField.get(), TreeChecks.path(item, "description"), "description には機能の説明を文字列で書いてください。");
        }
        List<MethodSelector> entrypoints = readEntrypoints(feature, item);
        if (featureId == null || entrypoints == null) {
            return null;
        }
        return new FeatureDefinition(featureId, description, entrypoints);
    }

    private @Nullable String readFeatureId(ObjectNode feature, String item, Set<String> seenIds) {
        String idItem = TreeChecks.path(item, "featureId");
        String fix = "featureId に英数字・_・- の1〜64文字で機能の ID を書いてください（例：featureId: ORDER_PLACE）。";
        Optional<Field> field = feature.field("featureId");
        if (field.isEmpty() || TreeChecks.isNull(field.get())) {
            checks.problem(field.map(Field::line).orElse(feature.line()), idItem, "featureId がありません。", fix);
            return null;
        }
        String featureId = checks.string(field.get(), idItem, fix);
        if (featureId == null) {
            return null;
        }
        if (!ID.matcher(featureId).matches()) {
            checks.problem(
                    field.get().line(), idItem, "featureId「" + DisplayText.quote(featureId) + "」の形が正しくありません。", fix);
            return null;
        }
        if (!seenIds.add(featureId)) {
            checks.problem(
                    field.get().line(),
                    idItem,
                    "featureId「" + featureId + "」が重複しています。",
                    "featureId は定義ファイルの中で一意にしてください（1つの機能に起点を複数書くときは、同じ機能の entrypoints に並べます）。");
            return null;
        }
        return featureId;
    }

    /** 起点の並びを読む。誤りがあれば null。 */
    private @Nullable List<MethodSelector> readEntrypoints(ObjectNode feature, String item) {
        String listItem = TreeChecks.path(item, "entrypoints");
        Optional<Field> field = feature.field("entrypoints");
        if (field.isEmpty()) {
            checks.problem(feature.line(), listItem, "entrypoints がありません。", METHOD_FORM);
            return null;
        }
        ArrayNode list = checks.array(field.get().value(), listItem, METHOD_FORM);
        if (list == null) {
            return null;
        }
        if (list.items().isEmpty()) {
            checks.problem(field.get().line(), listItem, "entrypoints が空です。", METHOD_FORM);
            return null;
        }
        Set<MethodSelector> selectors = new LinkedHashSet<>();
        boolean valid = true;
        for (int j = 0; j < list.items().size(); j++) {
            String entryItem = listItem + "[" + j + "]";
            MethodSelector selector = readEntrypoint(list.items().get(j), entryItem);
            if (selector == null) {
                valid = false;
            } else if (!selectors.add(selector)) {
                checks.problem(
                        list.items().get(j).line(),
                        entryItem + ".method",
                        "同じ機能の中に、同じ起点「" + DisplayText.quote(selector.text()) + "」が2回あります。",
                        "重複している起点を1つにしてください。");
                valid = false;
            }
        }
        return valid ? List.copyOf(selectors) : null;
    }

    private @Nullable MethodSelector readEntrypoint(DocumentNode node, String item) {
        ObjectNode entry = checks.object(node, item, METHOD_FORM);
        if (entry == null) {
            return null;
        }
        checks.unknownKeys(entry, item, ENTRYPOINT_KEYS);
        String methodItem = item + ".method";
        Optional<Field> field = entry.field("method");
        if (field.isEmpty() || TreeChecks.isNull(field.get())) {
            checks.problem(field.map(Field::line).orElse(entry.line()), methodItem, "method がありません。", METHOD_FORM);
            return null;
        }
        String text = checks.string(field.get(), methodItem, METHOD_FORM);
        if (text == null) {
            return null;
        }
        SignatureText.Result result = SignatureText.parse(text);
        if (!result.isValid()) {
            // 誤りの結果は必ず理由と直し方を持つ（SignatureText.error）
            checks.problem(
                    field.get().line(),
                    methodItem,
                    Objects.requireNonNull(result.reason()),
                    Objects.requireNonNull(result.fix()));
            return null;
        }
        return result.selector();
    }
}
