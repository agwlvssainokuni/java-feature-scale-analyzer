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
import cherry.fsa.core.MethodSelector;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * YAML のエントリポイント定義の読み込み（BR5.1・BR5.2、E2、NFR5.5）。
 *
 * <p>決まった record にだけ読み込み、多態の型の指定は使わない。タグ（{@code !!} などの型の指定）を含む入力と、10 MB を超える定義ファイルは入力の誤りにする。
 */
final class YamlDefinitionLoader implements DefinitionLoader {

    private static final Logger LOG = LoggerFactory.getLogger(YamlDefinitionLoader.class);

    /** 定義ファイルの大きさの上限（10 MB）。 */
    static final long MAX_DEFINITION_BYTES = 10L * 1024 * 1024;

    private static final Pattern FEATURE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private static final String ITEM_FILE = "--entrypoints";

    /** E2 のファイルの形。 */
    record EntrypointFile(String schemaVersion, List<FeatureEntry> features) {}

    /** E2 の features の1件。 */
    record FeatureEntry(String featureId, String description, List<EntrypointEntry> entrypoints) {}

    /** E2 の entrypoints の1件。 */
    record EntrypointEntry(String method) {}

    private final YAMLMapper mapper = YAMLMapper.builder().build();

    @Override
    public List<FeatureDefinition> loadEntrypoints(Path path) {
        String text = readText(path);
        rejectTags(path, text);
        if (text.isBlank()) {
            throw new FsaInputException(path, null, "features", "エントリポイント定義が空です。", "features に機能を1件以上書いてください。");
        }

        EntrypointFile file;
        try {
            file = mapper.readValue(text, EntrypointFile.class);
        } catch (JacksonException e) {
            throw new FsaInputException(
                    path,
                    lineOf(e),
                    null,
                    "エントリポイント定義の形が正しくありません（" + e.getOriginalMessage() + "）。",
                    "features の並びに featureId と entrypoints（method の並び）を書いてください。",
                    e);
        }
        if (file == null || file.features() == null || file.features().isEmpty()) {
            throw new FsaInputException(path, null, "features", "features がないか、空です。", "features に機能を1件以上書いてください。");
        }
        if (file.schemaVersion() != null && !file.schemaVersion().startsWith("1.")) {
            throw new FsaInputException(
                    path,
                    null,
                    "schemaVersion",
                    "schemaVersion が " + file.schemaVersion() + " で、このツールが読める 1.x ではありません。",
                    "schemaVersion を \"1.0\" にするか、省いてください。");
        }

        List<FeatureDefinition> features = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < file.features().size(); i++) {
            FeatureEntry entry = file.features().get(i);
            String item = "features[" + i + "]";
            if (entry == null) {
                throw new FsaInputException(path, null, item, "機能の項目が空です。", "featureId と entrypoints を書いてください。");
            }
            String featureId = entry.featureId();
            if (featureId == null || featureId.isEmpty()) {
                throw new FsaInputException(
                        path,
                        null,
                        item + ".featureId",
                        "featureId がありません。",
                        "featureId に英数字・_・- の1〜64文字で機能の ID を書いてください。");
            }
            if (!FEATURE_ID.matcher(featureId).matches()) {
                throw new FsaInputException(
                        path,
                        null,
                        item + ".featureId",
                        "featureId「" + featureId + "」の形が正しくありません。",
                        "featureId は英数字・_・- の1〜64文字にしてください。");
            }
            if (!seen.add(featureId)) {
                throw new FsaInputException(
                        path,
                        null,
                        item + ".featureId",
                        "featureId「" + featureId + "」が重複しています。",
                        "featureId は定義ファイルの中で一意にしてください。");
            }
            if (entry.entrypoints() == null || entry.entrypoints().isEmpty()) {
                throw new FsaInputException(
                        path,
                        null,
                        item + ".entrypoints",
                        "機能「" + featureId + "」の entrypoints がないか、空です。",
                        "entrypoints に method を1件以上書いてください。");
            }
            List<MethodSelector> selectors = new ArrayList<>();
            for (int j = 0; j < entry.entrypoints().size(); j++) {
                EntrypointEntry ep = entry.entrypoints().get(j);
                String epItem = item + ".entrypoints[" + j + "].method";
                if (ep == null || ep.method() == null || ep.method().isBlank()) {
                    throw new FsaInputException(
                            path,
                            null,
                            epItem,
                            "method がありません。",
                            "method に「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」を書いてください。");
                }
                try {
                    selectors.add(MethodSelector.parse(ep.method()));
                } catch (IllegalArgumentException e) {
                    throw new FsaInputException(
                            path,
                            null,
                            epItem,
                            "method「" + ep.method() + "」の形が正しくありません（" + e.getMessage() + "）。",
                            "「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」の形で、空白を入れずに書いてください。",
                            e);
                }
            }
            features.add(new FeatureDefinition(featureId, entry.description(), selectors));
        }
        LOG.debug("loaded {} features from {}", features.size(), path);
        return features;
    }

    private static String readText(Path path) {
        if (!Files.isRegularFile(path)) {
            throw new FsaInputException(
                    path,
                    null,
                    ITEM_FILE,
                    "エントリポイント定義のファイルがありません。",
                    "読めるエントリポイント定義（YAML）のファイルを --entrypoints に指定してください。");
        }
        try {
            long size = Files.size(path);
            if (size > MAX_DEFINITION_BYTES) {
                throw new FsaInputException(
                        path,
                        null,
                        ITEM_FILE,
                        "エントリポイント定義のファイルが大きすぎます（" + size + " バイト。上限は 10 MB）。",
                        "定義ファイルを 10 MB 以下にしてください。");
            }
            byte[] bytes = Files.readAllBytes(path);
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new FsaInputException(
                    path, null, ITEM_FILE, "エントリポイント定義が UTF-8 ではありません。", "定義ファイルを UTF-8 で保存してください。", e);
        } catch (IOException e) {
            throw new FsaInputException(
                    path, null, ITEM_FILE, "エントリポイント定義を読めません（" + e.getMessage() + "）。", "ファイルの読み取りの権限を確かめてください。", e);
        }
    }

    /** 型の指定（タグ）を含む入力を拒む（BR5.2）。 */
    private void rejectTags(Path path, String text) {
        try (JsonParser parser = mapper.createParser(text)) {
            while (parser.nextToken() != null) {
                Object tag = parser.getTypeId();
                if (tag != null) {
                    throw new FsaInputException(
                            path,
                            lineOf(parser.currentLocation()),
                            null,
                            "エントリポイント定義に型の指定（タグ「" + tag + "」）が含まれています。",
                            "! や !! で始まる型の指定を消し、文字列・並び・対応表だけで書いてください。");
                }
            }
        } catch (JacksonException e) {
            throw new FsaInputException(
                    path,
                    lineOf(e),
                    null,
                    "エントリポイント定義を YAML として読めません（" + e.getOriginalMessage() + "）。",
                    "YAML の書き方（字下げ・コロン・ハイフン）を確かめてください。",
                    e);
        }
    }

    private static Integer lineOf(JacksonException e) {
        return lineOf(e.getLocation());
    }

    private static Integer lineOf(TokenStreamLocation location) {
        return location != null && location.getLineNr() > 0 ? location.getLineNr() : null;
    }
}
