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

/** 定義ファイルの読み込み（C4、E2・E3）。u4 でエントリポイント定義の YAML / JSON を仕上げた。 */
public interface DefinitionLoader {

    /**
     * エントリポイント定義を読む（E2、u4 の BR3.1〜BR3.5）。形式は拡張子で決める（.yaml・.yml は YAML、.json は JSON）。
     *
     * @param path 定義ファイル
     * @return 機能の一覧（定義ファイルに書かれた順）
     * @throws cherry.fsa.core.FsaInputException 読めない・形が正しくないとき（誤りは最大 20 件まとめる）
     */
    List<FeatureDefinition> loadEntrypoints(Path path);

    /**
     * 基盤コード定義を読む（E3、u4 の BR4.1〜BR4.5）。形式は拡張子で決める（.yaml・.yml は YAML、.json は JSON、.csv は CSV）。
     *
     * @param path 定義ファイル
     * @return 規則の一覧（定義ファイルに書かれた順。0 件でもよい）
     * @throws cherry.fsa.core.FsaInputException 読めない・形が正しくないとき（誤りは最大 20 件まとめる）
     */
    List<PlatformRule> loadPlatformRules(Path path);

    /**
     * 既定の実装を作る。
     *
     * @return 定義の読み込みの部品
     */
    static DefinitionLoader create() {
        return new DefaultDefinitionLoader();
    }
}
