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
package cherry.fsa.linecount;

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import java.util.List;
import java.util.Objects;

/**
 * ファイルの行の分類（持ち主：LineClassifier）。
 *
 * @param relativePath 対象ルートからの相対パス
 * @param lineClasses 物理行ごとの分類（1 行目が添字 0）
 * @param totals code / comment / blank の合計
 * @param diagnostics 診断
 */
public record FileLineProfile(
        String relativePath, List<LineClass> lineClasses, LineCounts totals, List<Diagnostic> diagnostics) {

    public FileLineProfile {
        Objects.requireNonNull(relativePath, "relativePath");
        lineClasses = List.copyOf(lineClasses);
        Objects.requireNonNull(totals, "totals");
        diagnostics = List.copyOf(diagnostics);
    }

    /**
     * 行の分類を返す。
     *
     * @param line 行番号（1 から）
     * @return その行の分類
     */
    public LineClass lineClass(int line) {
        return lineClasses.get(line - 1);
    }
}
