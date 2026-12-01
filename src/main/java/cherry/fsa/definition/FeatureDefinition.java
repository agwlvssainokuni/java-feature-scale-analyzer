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

import cherry.fsa.core.MethodSelector;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 機能の定義（持ち主：DefinitionLoader）。
 *
 * @param featureId 機能の ID（英数字・{@code _}・{@code -}、1〜64 文字。定義ファイルの中で一意）
 * @param description 説明（なければ null）
 * @param entrypoints 起点の指定（1 件以上）
 */
public record FeatureDefinition(String featureId, @Nullable String description, List<MethodSelector> entrypoints) {

    public FeatureDefinition {
        Objects.requireNonNull(featureId, "featureId");
        entrypoints = List.copyOf(entrypoints);
        if (entrypoints.isEmpty()) {
            throw new IllegalArgumentException("a feature needs at least one entrypoint: " + featureId);
        }
    }
}
