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

import cherry.fsa.core.Diagnostic;
import java.util.List;
import java.util.Objects;

/**
 * 構造の解析の結果（C2）。
 *
 * @param files ファイルごとの計測（相対パスの辞書順）
 * @param methods メソッド（シグネチャの辞書順）
 * @param types 型（FQCN の辞書順）
 * @param parsed 構文木への参照（CallGraphBuilder と EntrypointSuggester だけが使う）
 * @param diagnostics 診断
 */
public record StructureResult(
        List<FileMeasurement> files,
        List<MethodUnit> methods,
        List<TypeUnit> types,
        ParsedSources parsed,
        List<Diagnostic> diagnostics) {

    public StructureResult {
        files = List.copyOf(files);
        methods = List.copyOf(methods);
        types = List.copyOf(types);
        Objects.requireNonNull(parsed, "parsed");
        diagnostics = List.copyOf(diagnostics);
    }
}
