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
import org.jspecify.annotations.Nullable;

/**
 * 按分の入力（C1、ADR-005）。AllocationEngine はこれだけを受け取る。
 *
 * @param runId 実行 ID
 * @param allocationMode 按分方式
 * @param features 機能の一覧（到達が 0 の機能も含む）
 * @param files ファイルごとの行数
 * @param methods メソッドごとの行数
 * @param reaches 機能ごとの到達
 * @param platformRules 基盤コード定義（--platform を読んだもの。指定がなければ空）
 * @param typeAnnotations 型のアノテーション（クラス単位の基盤指定に使う）
 */
public record AllocationInput(
        String runId,
        AllocationMode allocationMode,
        List<FeatureInput> features,
        List<FileInput> files,
        List<MethodInput> methods,
        List<ReachInput> reaches,
        List<PlatformRuleInput> platformRules,
        List<TypeAnnotationInput> typeAnnotations) {

    public AllocationInput {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(allocationMode, "allocationMode");
        features = List.copyOf(features);
        files = List.copyOf(files);
        methods = List.copyOf(methods);
        reaches = List.copyOf(reaches);
        platformRules = List.copyOf(platformRules);
        typeAnnotations = List.copyOf(typeAnnotations);
    }

    /**
     * 機能。
     *
     * @param featureId 機能の ID
     * @param description 説明（なければ null）
     */
    public record FeatureInput(String featureId, @Nullable String description) {
        public FeatureInput {
            Objects.requireNonNull(featureId, "featureId");
        }
    }

    /**
     * ファイルごとの行数。
     *
     * @param relativePath 対象ルートからの相対パス（{@code /} 区切り）
     * @param parseStatus 構文の解析の結果
     * @param totals ファイルの合計
     * @param outsideMethod メソッド外（未帰属を除く）
     * @param unattributed 未帰属
     */
    public record FileInput(
            String relativePath,
            ParseStatus parseStatus,
            LineCounts totals,
            LineCounts outsideMethod,
            LineCounts unattributed) {
        public FileInput {
            Objects.requireNonNull(relativePath, "relativePath");
            Objects.requireNonNull(parseStatus, "parseStatus");
            Objects.requireNonNull(totals, "totals");
            Objects.requireNonNull(outsideMethod, "outsideMethod");
            Objects.requireNonNull(unattributed, "unattributed");
        }
    }

    /**
     * メソッドごとの行数。
     *
     * @param signature シグネチャ
     * @param relativePath 宣言したファイル
     * @param declaringType 宣言した型
     * @param annotations アノテーションの FQCN
     * @param implicitRole 暗黙の役割
     * @param inMethod メソッド内の行数
     */
    public record MethodInput(
            MethodSignature signature,
            String relativePath,
            String declaringType,
            List<String> annotations,
            ImplicitRole implicitRole,
            LineCounts inMethod) {
        public MethodInput {
            Objects.requireNonNull(signature, "signature");
            Objects.requireNonNull(relativePath, "relativePath");
            Objects.requireNonNull(declaringType, "declaringType");
            annotations = List.copyOf(annotations);
            Objects.requireNonNull(implicitRole, "implicitRole");
            Objects.requireNonNull(inMethod, "inMethod");
        }
    }

    /**
     * 機能ごとの到達。
     *
     * @param featureId 機能の ID
     * @param signature 到達したメソッド
     * @param reachKind 到達の種別
     * @param callCount その機能の到達範囲にある呼び出し箇所の数
     */
    public record ReachInput(String featureId, MethodSignature signature, ReachKind reachKind, int callCount) {
        public ReachInput {
            Objects.requireNonNull(featureId, "featureId");
            Objects.requireNonNull(signature, "signature");
            Objects.requireNonNull(reachKind, "reachKind");
            if (callCount < 0) {
                throw new IllegalArgumentException("callCount must not be negative: " + callCount);
            }
        }
    }

    /**
     * 基盤コード定義の1件（C1。E3 を読んだ結果）。
     *
     * @param ruleId 規則の ID
     * @param granularity 単位
     * @param pattern パターン
     * @param matchBy 当てはめ方
     */
    public record PlatformRuleInput(String ruleId, Granularity granularity, String pattern, MatchBy matchBy) {

        /** 基盤の指定の単位。 */
        public enum Granularity {
            /** ファイル単位。 */
            FILE,
            /** クラス単位。 */
            CLASS,
            /** メソッド単位。 */
            METHOD
        }

        /** 基盤の指定の当てはめ方。 */
        public enum MatchBy {
            /** glob。 */
            GLOB,
            /** FQCN。 */
            FQCN,
            /** パッケージ。 */
            PACKAGE,
            /** 名前の末尾。 */
            SUFFIX,
            /** アノテーション。 */
            ANNOTATION,
            /** シグネチャ。 */
            SIGNATURE
        }

        public PlatformRuleInput {
            Objects.requireNonNull(ruleId, "ruleId");
            Objects.requireNonNull(granularity, "granularity");
            Objects.requireNonNull(pattern, "pattern");
            Objects.requireNonNull(matchBy, "matchBy");
        }
    }

    /**
     * 型のアノテーション（C1。クラス単位の基盤指定に使う）。
     *
     * @param fqcn 型の FQCN
     * @param relativePath 宣言したファイル
     * @param annotations アノテーションの FQCN
     */
    public record TypeAnnotationInput(String fqcn, String relativePath, List<String> annotations) {
        public TypeAnnotationInput {
            Objects.requireNonNull(fqcn, "fqcn");
            Objects.requireNonNull(relativePath, "relativePath");
            annotations = List.copyOf(annotations);
        }
    }
}
