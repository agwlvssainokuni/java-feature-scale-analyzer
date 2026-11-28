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
package cherry.fsa.scan;

import java.nio.file.Path;
import java.util.Objects;

/**
 * 解析の対象のソースファイル（持ち主：ProjectScanner）。
 *
 * @param relativePath 対象ルートからの相対パス（区切りは {@code /}。一意）
 * @param modulePath そのファイルを含む最も深いモジュールのパス（u4 の BR1.4）
 * @param isTestCode テストのコードかどうか（u4 の BR2.2）
 * @param absolutePath 内容を読むための絶対パス（ProjectScanner が対象ルートの中にあることを確かめたもの）
 */
public record SourceFile(String relativePath, String modulePath, boolean isTestCode, Path absolutePath) {

    public SourceFile {
        Objects.requireNonNull(relativePath, "relativePath");
        Objects.requireNonNull(modulePath, "modulePath");
        Objects.requireNonNull(absolutePath, "absolutePath");
        if (relativePath.isEmpty() || relativePath.contains("\\")) {
            throw new IllegalArgumentException("relativePath must be non-empty and use '/': " + relativePath);
        }
    }
}
