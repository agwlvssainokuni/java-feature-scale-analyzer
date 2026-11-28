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

import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import java.nio.file.Path;
import java.util.Objects;

/**
 * 基盤コードの規則（持ち主：DefinitionLoader。entities.md、E3、BR4）。
 *
 * <p>何に当てはまるか（BR4.6）を当てはめるのは u5 の AllocationEngine。{@link #toInput()} で C1 の {@link PlatformRuleInput} にして渡す。
 *
 * @param ruleId 規則の ID（ファイルの中で一意。省略時は {@code rule-<並びの番号>}）
 * @param granularity 粒度
 * @param matchBy 当て方（BR4.2 の組み合わせだけ）
 * @param pattern 書かれたパターン
 * @param sourceFile 読んだ定義ファイル
 * @param sourceLine 規則が始まる行（1 から）
 */
public record PlatformRule(
        String ruleId, Granularity granularity, MatchBy matchBy, String pattern, Path sourceFile, int sourceLine) {

    public PlatformRule {
        Objects.requireNonNull(ruleId, "ruleId");
        Objects.requireNonNull(granularity, "granularity");
        Objects.requireNonNull(matchBy, "matchBy");
        Objects.requireNonNull(pattern, "pattern");
        Objects.requireNonNull(sourceFile, "sourceFile");
        if (sourceLine < 1) {
            throw new IllegalArgumentException("sourceLine must be 1 or more: " + sourceLine);
        }
        if (!isAllowed(granularity, matchBy)) {
            throw new IllegalArgumentException("not an allowed combination: " + granularity + "/" + matchBy);
        }
    }

    /**
     * 粒度と当て方の組が BR4.2 の組み合わせか。
     *
     * @param granularity 粒度
     * @param matchBy 当て方
     * @return 認める組なら true
     */
    public static boolean isAllowed(Granularity granularity, MatchBy matchBy) {
        return switch (granularity) {
            case FILE -> matchBy == MatchBy.GLOB;
            case CLASS ->
                matchBy == MatchBy.FQCN
                        || matchBy == MatchBy.PACKAGE
                        || matchBy == MatchBy.SUFFIX
                        || matchBy == MatchBy.ANNOTATION;
            case METHOD -> matchBy == MatchBy.SIGNATURE;
        };
    }

    /**
     * 按分の入力の形にする（C1）。
     *
     * @return 按分の入力の基盤コード定義
     */
    public PlatformRuleInput toInput() {
        return new PlatformRuleInput(ruleId, granularity, pattern, matchBy);
    }
}
