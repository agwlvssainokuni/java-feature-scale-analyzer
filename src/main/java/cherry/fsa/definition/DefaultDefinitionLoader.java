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

import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.definition.SafeDocuments.Format;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 定義ファイルの読み込みの既定の実装（C4、u1 の YamlDefinitionLoader を置き換える。BR3・BR6.1）。
 *
 * <p>{@link SafeDocuments} で位置つきの木として読み、項目ごとに確かめて誤りを集める。誤りがあれば、行の順に最大 20 件と「ほかに N 件」を持つ入力の誤りにする。
 */
final class DefaultDefinitionLoader implements DefinitionLoader {

    private static final Logger LOG = LoggerFactory.getLogger(DefaultDefinitionLoader.class);

    /** エントリポイント定義の項目の名前（誤りの表示に使う）。 */
    static final String ENTRYPOINTS_ITEM = "--entrypoints";

    /** 基盤コード定義の項目の名前（誤りの表示に使う）。 */
    static final String PLATFORM_ITEM = "--platform";

    @Override
    public List<FeatureDefinition> loadEntrypoints(Path path) {
        Optional<Format> format = Format.of(path).filter(f -> f != Format.CSV);
        if (format.isEmpty()) {
            throw new FsaInputException(
                    path,
                    null,
                    ENTRYPOINTS_ITEM,
                    "エントリポイント定義の拡張子が正しくありません。",
                    "エントリポイント定義は YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。");
        }
        SafeDocuments.Document document = SafeDocuments.readTree(path, ENTRYPOINTS_ITEM, format.get());
        List<InputProblem> problems = new ArrayList<>(document.problems());
        List<FeatureDefinition> features = List.of();
        if (document.root() != null || problems.isEmpty()) {
            features = new EntrypointDefinitionReader(new TreeChecks(path, problems)).read(document.root());
        }
        if (!problems.isEmpty()) {
            throw FsaInputException.of(TreeChecks.sortedByLine(problems));
        }
        LOG.debug("loaded {} features from {}", features.size(), path);
        return features;
    }

    @Override
    public List<PlatformRule> loadPlatformRules(Path path) {
        Optional<Format> format = Format.of(path);
        if (format.isEmpty()) {
            throw new FsaInputException(
                    path,
                    null,
                    PLATFORM_ITEM,
                    "基盤コード定義の拡張子が正しくありません。",
                    "基盤コード定義は YAML（.yaml・.yml）・JSON（.json）・CSV（.csv）のどれかで書き、その拡張子を付けてください。");
        }
        List<InputProblem> problems = new ArrayList<>();
        PlatformRuleReader reader = new PlatformRuleReader(new TreeChecks(path, problems), path);
        List<PlatformRule> rules = List.of();
        if (format.get() == Format.CSV) {
            SafeDocuments.CsvDocument csv = SafeDocuments.readCsv(path, PLATFORM_ITEM);
            problems.addAll(csv.problems());
            if (problems.isEmpty()) {
                rules = reader.readCsv(csv.rows());
            }
        } else {
            SafeDocuments.Document document = SafeDocuments.readTree(path, PLATFORM_ITEM, format.get());
            problems.addAll(document.problems());
            if (document.root() != null || problems.isEmpty()) {
                rules = reader.readTree(document.root());
            }
        }
        if (!problems.isEmpty()) {
            throw FsaInputException.of(TreeChecks.sortedByLine(problems));
        }
        LOG.debug("loaded {} platform rules from {}", rules.size(), path);
        return rules;
    }
}
