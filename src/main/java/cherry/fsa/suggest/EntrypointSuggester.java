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

import cherry.fsa.structure.StructureResult;
import java.nio.file.Path;
import java.util.List;

/**
 * エントリポイントの候補の抽出とひな形の出力（C6、FR6.1、ADR-006）。
 *
 * <p>候補は構造の解析の結果（u2）だけから拾い、到達解析と按分は使わない。
 */
public interface EntrypointSuggester {

    /**
     * 候補を拾う（WF2、BR1・BR2・BR3.1）。
     *
     * @param structure 構造の解析の結果
     * @return 候補（シグネチャの辞書順。仮の機能 ID と説明つき）
     */
    List<EntrypointCandidate> suggest(StructureResult structure);

    /**
     * 候補から、エントリポイント定義（E2）のひな形の YAML を書く（BR3.1〜BR3.3）。出力先の既存のファイルは上書きしない。
     *
     * @param candidates 候補（0 件なら空のひな形）
     * @param output 出力先
     * @throws cherry.fsa.core.FsaInputException 出力先が既にある・親のディレクトリがない・書けないとき（終了コード 1）
     */
    void writeTemplate(List<EntrypointCandidate> candidates, Path output);

    /**
     * 既定の実装を作る。
     *
     * @param toolVersion ツールの版（ひな形の先頭のコメントに書く。英数字・{@code .}・{@code -} 以外を含めば書かない）。cli が ToolVersion から取って渡す
     * @return 候補の抽出の部品
     */
    static EntrypointSuggester create(String toolVersion) {
        return new DefaultEntrypointSuggester(new TemplateWriter(toolVersion), TemplateFileWriter.create());
    }
}
