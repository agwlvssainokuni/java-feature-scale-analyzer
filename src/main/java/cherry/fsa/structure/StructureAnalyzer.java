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
package cherry.fsa.structure;

import cherry.fsa.core.MethodSelector;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.scan.SourceFile;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** メソッドの範囲と6区分（C2、BR4.1〜BR4.6）。 */
public interface StructureAnalyzer {

    /**
     * ファイルを構文解析し、メソッドの範囲・6区分・帰属・暗黙の役割を決める。
     *
     * @param files 対象のファイル
     * @param profiles 相対パスごとの行の分類
     * @param entrypoints エントリポイントの指定（当てはまるメソッドを ENTRY_POINT にする。BR4.5）
     * @return 構造の解析の結果
     */
    StructureResult analyze(
            List<SourceFile> files, Map<String, FileLineProfile> profiles, Set<MethodSelector> entrypoints);

    /**
     * JavaParser（Java 25）による既定の実装を作る。
     *
     * @return 構造の解析の部品
     */
    static StructureAnalyzer create() {
        return new JavaParserStructureAnalyzer();
    }
}
