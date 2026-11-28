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

import java.nio.file.Path;
import java.util.List;

/** 定義ファイルの読み込み（C4、E2）。u1 はエントリポイント定義（YAML）だけ。基盤コード定義は u4。 */
public interface DefinitionLoader {

    /**
     * エントリポイント定義を読む（BR5.1〜BR5.3）。
     *
     * @param path 定義ファイル
     * @return 機能の一覧（定義ファイルに書かれた順）
     * @throws cherry.fsa.core.FsaInputException 読めない・形が正しくないとき
     */
    List<FeatureDefinition> loadEntrypoints(Path path);

    /**
     * YAML の既定の実装を作る。
     *
     * @return 定義の読み込みの部品
     */
    static DefinitionLoader create() {
        return new YamlDefinitionLoader();
    }
}
