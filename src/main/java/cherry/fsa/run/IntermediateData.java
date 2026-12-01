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
package cherry.fsa.run;

import cherry.fsa.callgraph.UnresolvedCall;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.Diagnostic;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 元の実行の中間データ（C5 の IntermediateData。持ち主：RunStore）。
 *
 * <p>C5 の4つの項目に、report の要約とレポートの要確認の節に要るものを互換のある追加として足した（security-design.md 6：呼び出し箇所と未解決の呼び出しは、全件をメモリに持たず、件数と理由ごとの最初の
 * {@value #MAX_SAMPLES_PER_REASON} 件だけを持つ）。
 *
 * @param run 元の実行（runDirectory は --run-dir、settings は run.json の settings）
 * @param allocationInput 中間データだけから組み立てた按分の入力（runId は元の実行 ID。platformRules は platform-rules.jsonl の規則）
 * @param entrypointDefinitionDigest run.json のエントリポイント定義の digest
 * @param diagnostics ①②の段階の診断（diagnostics.jsonl の書かれた順。③の段階の EQUAL_SPLIT_FALLBACK・MESSAGE_FALLBACK を除く）
 * @param callSiteCount 呼び出し箇所の数
 * @param unresolvedCountsByReason 未解決の呼び出しの理由ごとの件数（0 件の理由は入れない）
 * @param unresolvedSamples 未解決の呼び出しの一覧（理由ごとに、ファイル・行の順で最初の {@value #MAX_SAMPLES_PER_REASON} 件まで）
 * @param unparsedFiles 解析できなかったファイル（相対パスの順。全件）
 */
public record IntermediateData(
        Run run,
        AllocationInput allocationInput,
        String entrypointDefinitionDigest,
        List<Diagnostic> diagnostics,
        int callSiteCount,
        Map<UnresolvedCall.Reason, Integer> unresolvedCountsByReason,
        List<UnresolvedCall> unresolvedSamples,
        List<UnparsedFile> unparsedFiles) {

    /** 理由ごとに持つ未解決の呼び出しの数（BR8.3）。 */
    public static final int MAX_SAMPLES_PER_REASON = 50;

    /**
     * 解析できなかったファイル。
     *
     * @param relativePath 相対パス
     * @param reason 解析できなかった理由
     */
    public record UnparsedFile(
            String relativePath, @Nullable String reason) {
        public UnparsedFile {
            Objects.requireNonNull(relativePath, "relativePath");
        }
    }

    public IntermediateData {
        Objects.requireNonNull(run, "run");
        Objects.requireNonNull(allocationInput, "allocationInput");
        Objects.requireNonNull(entrypointDefinitionDigest, "entrypointDefinitionDigest");
        diagnostics = List.copyOf(diagnostics);
        EnumMap<UnresolvedCall.Reason, Integer> counts = new EnumMap<>(UnresolvedCall.Reason.class);
        counts.putAll(unresolvedCountsByReason);
        unresolvedCountsByReason = Collections.unmodifiableMap(counts);
        unresolvedSamples = List.copyOf(unresolvedSamples);
        unparsedFiles = List.copyOf(unparsedFiles);
    }
}
