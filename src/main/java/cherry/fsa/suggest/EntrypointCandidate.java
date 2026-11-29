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
package cherry.fsa.suggest;

import cherry.fsa.core.MethodSignature;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * エントリポイントの候補（持ち主：EntrypointSuggester。entities.md）。
 *
 * @param signature 候補のメソッド（構造の解析の MethodUnit のシグネチャ）
 * @param triggerKind 候補の種類（BR1.6 の順で1つ）
 * @param triggerAnnotation メソッドに実際に付いていたアノテーションの FQCN（合成ならその FQCN）。RUNNER は実装したインターフェースの FQCN
 * @param suggestedFeatureId 仮の機能 ID（英数字・{@code _} の1〜64 文字。候補の中で一意。BR2.2・BR2.3）
 * @param description 入口の説明（BR3.1。例：{@code GET /orders/{id}}）
 * @param relativePath 宣言したファイルの相対パス
 * @param line メソッドの宣言の始まりの行
 */
public record EntrypointCandidate(
        MethodSignature signature,
        TriggerKind triggerKind,
        String triggerAnnotation,
        String suggestedFeatureId,
        String description,
        String relativePath,
        int line) {

    /** 仮の機能 ID の形（E2 の featureId の決まりの中で、BR2.2 が作る形）。 */
    static final Pattern FEATURE_ID = Pattern.compile("[A-Za-z0-9_]{1,64}");

    public EntrypointCandidate {
        Objects.requireNonNull(signature, "signature");
        Objects.requireNonNull(triggerKind, "triggerKind");
        Objects.requireNonNull(triggerAnnotation, "triggerAnnotation");
        Objects.requireNonNull(suggestedFeatureId, "suggestedFeatureId");
        if (!FEATURE_ID.matcher(suggestedFeatureId).matches()) {
            throw new IllegalArgumentException("invalid suggestedFeatureId: '" + suggestedFeatureId + "'");
        }
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(relativePath, "relativePath");
        if (line < 1) {
            throw new IllegalArgumentException("line must be 1 or more: " + line);
        }
    }
}
