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
package cherry.fsa.allocation;

import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.TypeAnnotationInput;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.Glob;
import cherry.fsa.core.MethodSelector;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * 基盤コード定義の当てはめ（BR1.1・BR1.2・BR4.6）。
 *
 * <p>まず FILE / GLOB の規則だけを定義に書いた順に見て、最初に当てはまった規則をファイル全体に使う。どれも当てはまらなければ、メソッドごとに CLASS・METHOD
 * の規則を定義に書いた順に見て、最初に当てはまった規則を使う。
 */
final class PlatformMatcher {

    /** 規則を当てはめの形にしたもの。ファイル単位の規則は filePredicate だけ、ほかは methodPredicate だけを持つ。 */
    private record Compiled(
            String ruleId,
            @Nullable Predicate<String> filePredicate,
            @Nullable Predicate<MethodInput> methodPredicate) {}

    private final List<Compiled> fileRules = new ArrayList<>();
    private final List<Compiled> methodRules = new ArrayList<>();
    private final Map<String, List<String>> typeAnnotations = new HashMap<>();

    PlatformMatcher(List<PlatformRuleInput> rules, List<TypeAnnotationInput> types) {
        for (TypeAnnotationInput type : types) {
            typeAnnotations.put(type.fqcn(), type.annotations());
        }
        for (PlatformRuleInput rule : rules) {
            if (rule.granularity() == Granularity.FILE) {
                Glob glob = compileGlob(rule);
                fileRules.add(new Compiled(rule.ruleId(), glob::matches, null));
            } else {
                methodRules.add(new Compiled(rule.ruleId(), null, methodPredicate(rule)));
            }
        }
    }

    /**
     * ファイル単位の規則で当てはまる最初の規則。
     *
     * @param relativePath ファイルの相対パス
     * @return 規則の id（なければ空）
     */
    Optional<String> fileRule(String relativePath) {
        for (Compiled rule : fileRules) {
            // fileRules にはファイル単位の規則だけを入れる（コンストラクタ）ので、filePredicate は必ずある
            if (Objects.requireNonNull(rule.filePredicate()).test(relativePath)) {
                return Optional.of(rule.ruleId());
            }
        }
        return Optional.empty();
    }

    /**
     * クラス単位・メソッド単位の規則で当てはまる最初の規則。
     *
     * @param method メソッド
     * @return 規則の id（なければ空）
     */
    Optional<String> methodRule(MethodInput method) {
        for (Compiled rule : methodRules) {
            // methodRules にはクラス単位・メソッド単位の規則だけを入れる（コンストラクタ）ので、methodPredicate は必ずある
            if (Objects.requireNonNull(rule.methodPredicate()).test(method)) {
                return Optional.of(rule.ruleId());
            }
        }
        return Optional.empty();
    }

    private static Glob compileGlob(PlatformRuleInput rule) {
        try {
            return Glob.compile(rule.pattern());
        } catch (IllegalArgumentException e) {
            // 定義の読み込みと中間データの読み込みで確かめた後なので、ここに来るのは不具合
            throw new FsaInternalException("invalid glob in platform rule " + rule.ruleId() + ": " + e.getMessage(), e);
        }
    }

    private Predicate<MethodInput> methodPredicate(PlatformRuleInput rule) {
        String pattern = rule.pattern();
        return switch (rule.matchBy()) {
            case FQCN ->
                m -> m.declaringType().equals(pattern) || m.declaringType().startsWith(pattern + "$");
            case PACKAGE ->
                m -> {
                    String packageName = packageOf(m.declaringType());
                    return packageName.equals(pattern) || packageName.startsWith(pattern + ".");
                };
            case SUFFIX -> m -> simpleName(m.declaringType()).endsWith(pattern);
            case ANNOTATION ->
                m -> typeAnnotations.getOrDefault(m.declaringType(), List.of()).contains(pattern);
            case SIGNATURE -> {
                MethodSelector selector = selector(rule);
                yield m -> selector.matches(m.signature());
            }
            case GLOB -> throw new FsaInternalException("GLOB is only for FILE rules: " + rule.ruleId());
        };
    }

    private static MethodSelector selector(PlatformRuleInput rule) {
        try {
            return MethodSelector.parse(rule.pattern());
        } catch (IllegalArgumentException e) {
            throw new FsaInternalException(
                    "invalid signature in platform rule " + rule.ruleId() + ": " + e.getMessage(), e);
        }
    }

    /** 型のパッケージ（最後の {@code .} の前。入れ子の型の {@code $} は単純名の側にある）。 */
    private static String packageOf(String fqcn) {
        int dot = fqcn.lastIndexOf('.');
        return dot < 0 ? "" : fqcn.substring(0, dot);
    }

    /** 型の単純名（最後の {@code .} と {@code $} の後）。 */
    private static String simpleName(String fqcn) {
        int cut = Math.max(fqcn.lastIndexOf('.'), fqcn.lastIndexOf('$'));
        return fqcn.substring(cut + 1);
    }
}
