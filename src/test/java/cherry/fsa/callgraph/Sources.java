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
package cherry.fsa.callgraph;

import cherry.fsa.core.MethodSelector;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.structure.StructureAnalyzer;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** テストのソースを一時ディレクトリに書き、構造の解析の結果を作る。 */
final class Sources {

    private final Path root;
    private final List<SourceFile> files = new ArrayList<>();
    private final Map<String, FileLineProfile> profiles = new HashMap<>();

    Sources(Path root) {
        this.root = root;
    }

    /**
     * ソースを足す。
     *
     * @param relativePath 対象ルートからの相対パス（{@code /} 区切り）
     * @param content ソース
     * @return この部品
     * @throws IOException 書き込みに失敗したとき
     */
    Sources add(String relativePath, String content) throws IOException {
        Path file = root.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
        SourceFile sourceFile = new SourceFile(relativePath, ".", false, file);
        files.add(sourceFile);
        profiles.put(relativePath, LineClassifier.create().classify(sourceFile, Files.readAllBytes(file)));
        return this;
    }

    /**
     * 構造の解析をする。
     *
     * @return 構造の解析の結果
     */
    StructureResult analyze() {
        return analyze(Set.of());
    }

    /**
     * 構造の解析をする。
     *
     * @param entrypoints エントリポイントの指定
     * @return 構造の解析の結果
     */
    StructureResult analyze(Set<MethodSelector> entrypoints) {
        return StructureAnalyzer.create().analyze(files, profiles, entrypoints);
    }
}
