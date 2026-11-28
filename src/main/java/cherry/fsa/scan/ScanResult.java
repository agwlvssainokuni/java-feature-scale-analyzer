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

import cherry.fsa.core.Diagnostic;
import java.util.List;

/**
 * 列挙の結果（C4）。
 *
 * @param modules モジュール（modulePath の辞書順。ルートの {@code "."} を必ず含み、外したモジュールも excluded = true で含む）
 * @param sourceFiles ソースファイル（相対パスの辞書順）
 * @param diagnostics 診断（辿らなかった記号リンク、MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE・EXCLUDED_BY_DEFAULT）
 */
public record ScanResult(List<Module> modules, List<SourceFile> sourceFiles, List<Diagnostic> diagnostics) {

    public ScanResult {
        modules = List.copyOf(modules);
        sourceFiles = List.copyOf(sourceFiles);
        diagnostics = List.copyOf(diagnostics);
    }
}
