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

import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * EntrypointSuggester の既定の実装（WF2、C6）。対応表 → 候補の拾い方 → 機能 ID → 説明 の順に組み合わせ、ひな形は TemplateWriter と
 * TemplateFileWriter で書く。
 */
final class DefaultEntrypointSuggester implements EntrypointSuggester {

    private final TemplateWriter templateWriter;
    private final TemplateFileWriter fileWriter;

    /**
     * 部品を受け取って作る。
     *
     * @param templateWriter ひな形の YAML の組み立て
     * @param fileWriter 上書きしない書き出し
     */
    DefaultEntrypointSuggester(TemplateWriter templateWriter, TemplateFileWriter fileWriter) {
        this.templateWriter = Objects.requireNonNull(templateWriter, "templateWriter");
        this.fileWriter = Objects.requireNonNull(fileWriter, "fileWriter");
    }

    @Override
    public List<EntrypointCandidate> suggest(StructureResult structure) {
        // WF2 1：ソースのアノテーション型から対応表を作る（BR1.1）
        AnnotationCatalog catalog = AnnotationCatalog.of(structure.types());
        // WF2 2・3：候補を拾い、除外を当て、種類を1つにする（BR1.2〜BR1.6）。シグネチャの辞書順
        List<CandidateFinder.Found> found = CandidateFinder.find(structure, catalog);
        // WF2 4：機能 ID（BR2）と説明（BR3.1。構文木は専用スレッドの上で読む）
        Map<MethodSignature, String> ids = FeatureIdNamer.assign(
                found.stream().map(f -> f.method().signature()).toList());
        Map<MethodSignature, String> descriptions = MappingDescriber.describeAll(structure.parsed(), catalog, found);
        List<EntrypointCandidate> candidates = new ArrayList<>(found.size());
        for (CandidateFinder.Found f : found) {
            MethodUnit method = f.method();
            candidates.add(new EntrypointCandidate(
                    method.signature(),
                    f.triggerKind(),
                    f.triggerAnnotation(),
                    // 機能 ID と説明は、found のすべての候補について作ってある
                    Objects.requireNonNull(ids.get(method.signature())),
                    Objects.requireNonNull(descriptions.get(method.signature())),
                    method.relativePath(),
                    method.startLine()));
        }
        return List.copyOf(candidates);
    }

    @Override
    public void writeTemplate(List<EntrypointCandidate> candidates, Path output) {
        Objects.requireNonNull(output, "output");
        fileWriter.writeNew(output, templateWriter.write(candidates));
    }
}
