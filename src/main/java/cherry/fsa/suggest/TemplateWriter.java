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

import cherry.fsa.core.FsaInternalException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;
import tools.jackson.dataformat.yaml.YAMLWriteFeature;

/**
 * エントリポイント定義（E2）のひな形の YAML を組み立てる（BR3.1・BR3.3、NFR11.1、security-design.md 1）。
 *
 * <p>文字列をつないで YAML を作らず、Jackson の木（{@link ObjectNode}）を組み立てて書く（木には型の情報がないので、タグ・アンカー・別名は出ない）。文字列は必ず引用し（{@code MINIMIZE_QUOTES} を無効と明示）、{@code ---} を書かず、長い値を折り返さない。改行は Jackson の設定に頼らず
 * LF にそろえ、UTF-8 のバイト列にする。日時は書かない（同じ入力なら同じバイト列。NFR3）。
 */
final class TemplateWriter {

    /** ひな形に書く E2 の版。 */
    static final String SCHEMA_VERSION = "1.0";

    /** 先頭のコメントに書いてよい版の形（英数字・{@code .}・{@code -} だけ）。 */
    static final Pattern TOOL_VERSION = Pattern.compile("[A-Za-z0-9.-]{1,64}");

    /** 先頭のコメントの注意の行。 */
    static final String NOTE_LINE = "# 機能 ID と説明は仮の値です。直してから使ってください。";

    /** 候補がないときの先頭のコメントの行。 */
    static final String EMPTY_LINE = "# 候補がありませんでした。機能を手で書いてください。";

    private static final YAMLMapper MAPPER = YAMLMapper.builder()
            .disable(YAMLWriteFeature.MINIMIZE_QUOTES)
            .disable(YAMLWriteFeature.WRITE_DOC_START_MARKER)
            .disable(YAMLWriteFeature.SPLIT_LINES)
            .build();

    /** ツールの版（先頭のコメントに書けない版のときは null）。 */
    private final @Nullable String toolVersion;

    /**
     * 書き出しを作る。
     *
     * @param toolVersion ツールの版（英数字・{@code .}・{@code -} 以外を含めば、先頭のコメントに版を書かない）
     */
    TemplateWriter(@Nullable String toolVersion) {
        this.toolVersion =
                toolVersion != null && TOOL_VERSION.matcher(toolVersion).matches() ? toolVersion : null;
    }

    /**
     * ひな形の YAML を作る。
     *
     * @param candidates 候補（0 件なら {@code features: []} の空のひな形）
     * @return UTF-8・LF のバイト列
     */
    byte[] write(List<EntrypointCandidate> candidates) {
        List<EntrypointCandidate> sorted = new ArrayList<>(candidates);
        sorted.sort(Comparator.comparing(EntrypointCandidate::signature));
        ObjectNode root = MAPPER.createObjectNode();
        root.put("schemaVersion", SCHEMA_VERSION);
        ArrayNode features = root.putArray("features");
        for (EntrypointCandidate candidate : sorted) {
            ObjectNode feature = features.addObject();
            feature.put("featureId", candidate.suggestedFeatureId());
            feature.put("description", candidate.description());
            feature.putArray("entrypoints")
                    .addObject()
                    .put("method", candidate.signature().text());
        }
        String yaml;
        try {
            yaml = MAPPER.writeValueAsString(root);
        } catch (JacksonException e) {
            throw new FsaInternalException("cannot write the entrypoint template", e);
        }
        StringBuilder text = new StringBuilder();
        text.append(headerLine()).append('\n');
        text.append(NOTE_LINE).append('\n');
        if (sorted.isEmpty()) {
            text.append(EMPTY_LINE).append('\n');
        }
        text.append(yaml.replace("\r\n", "\n").replace('\r', '\n'));
        if (text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        }
        return text.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String headerLine() {
        return toolVersion == null
                ? "# fsa が出力したエントリポイント定義のひな形です。"
                : "# fsa " + toolVersion + " が出力したエントリポイント定義のひな形です。";
    }
}
