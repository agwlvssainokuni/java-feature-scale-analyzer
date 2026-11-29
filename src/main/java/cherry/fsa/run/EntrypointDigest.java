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
package cherry.fsa.run;

import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.definition.FeatureDefinition;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeSet;
import tools.jackson.core.JsonEncoding;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.ObjectWriteContext;
import tools.jackson.core.json.JsonFactory;

/**
 * エントリポイント定義の digest（BR6.2）。analyze が run.json に書き、report が渡された定義と比べる。
 *
 * <p>正規化：機能を featureId の辞書順に並べ、各機能を {@code {"description", "entrypoints", "featureId"}}（キーの辞書順。description
 * がなければ空の文字列、entrypoints は各指定の正規形の文字列を辞書順に並べて重複を除いたもの）にした JSON の配列を、空白なしで書いた UTF-8 のバイト列の SHA-256。キーを辞書順に1つずつ書くので、Jackson
 * の ORDER_MAP_ENTRIES_BY_KEYS と SORT_PROPERTIES_ALPHABETICALLY で書いたものと同じバイト列になる。定義の書き方（YAML か JSON か・字下げ・機能と起点の順・コメント）が違っても、中身が同じなら同じ
 * digest になる。
 */
public final class EntrypointDigest {

    private static final String PREFIX = "sha256:";

    private static final JsonFactory FACTORY = JsonFactory.builder().build();

    private EntrypointDigest() {}

    /**
     * 定義の digest を作る。
     *
     * @param features 読んだエントリポイント定義
     * @return {@code sha256:<64 桁の小文字の 16 進>}
     */
    public static String digestOf(List<FeatureDefinition> features) {
        List<FeatureDefinition> sorted = new ArrayList<>(features);
        sorted.sort(Comparator.comparing(FeatureDefinition::featureId));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (JsonGenerator g = FACTORY.createGenerator(ObjectWriteContext.empty(), bytes, JsonEncoding.UTF8)) {
            g.writeStartArray();
            for (FeatureDefinition feature : sorted) {
                TreeSet<String> entrypoints = new TreeSet<>();
                for (MethodSelector selector : feature.entrypoints()) {
                    entrypoints.add(selector.text());
                }
                g.writeStartObject();
                g.writeStringProperty("description", feature.description() == null ? "" : feature.description());
                g.writeArrayPropertyStart("entrypoints");
                for (String entrypoint : entrypoints) {
                    g.writeString(entrypoint);
                }
                g.writeEndArray();
                g.writeStringProperty("featureId", feature.featureId());
                g.writeEndObject();
            }
            g.writeEndArray();
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
            return PREFIX + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new FsaInternalException("SHA-256 is not available", e);
        }
    }
}
