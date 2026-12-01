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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.InputProblem;
import cherry.fsa.core.InputText;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.snakeyaml.engine.v2.api.LoadSettings;
import org.snakeyaml.engine.v2.events.AliasEvent;
import org.snakeyaml.engine.v2.events.CollectionStartEvent;
import org.snakeyaml.engine.v2.events.DocumentStartEvent;
import org.snakeyaml.engine.v2.events.Event;
import org.snakeyaml.engine.v2.events.NodeEvent;
import org.snakeyaml.engine.v2.events.ScalarEvent;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.core.io.IOContext;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.dataformat.csv.CsvFactory;
import tools.jackson.dataformat.csv.CsvReadFeature;
import tools.jackson.dataformat.yaml.YAMLFactory;
import tools.jackson.dataformat.yaml.YAMLParser;

/**
 * 定義ファイルと設定ファイルを、位置つきの木として安全に読む（NFR10.1〜NFR10.3、BR3.5、security-design.md 2）。
 *
 * <p>本文は {@link InputText#readUtf8} で読む（10 MB・通常のファイル・UTF-8）。YAML と JSON は Jackson の字句の読み込み（{@link JsonParser}）で字句を読みながら、位置を覚えた木（{@link
 * DocumentNode}）を自前で組み立てる。誤りは集めて返し、字句として読めない（構文の誤り）ときは、その時点で読むのをやめる。
 *
 * <ul>
 *   <li>段1（字句）：タグ・アンカー・別名・2つめの文書・入れ子の深さ（{@value #MAX_DEPTH} 段まで）。YAML の字句の出来事（snakeyaml-engine の {@link Event}）を1つずつ確かめるので、値に付いたアンカーやキーに付いたタグも見逃さない
 *   <li>段2（木）：同じキーの重複・マージキー {@code <<}
 * </ul>
 *
 * <p>Jackson の多態の型（default typing・{@code @JsonTypeInfo}）は使わない。CSV は jackson-dataformat-csv の字句の読み込みで、行と列にする。
 */
public final class SafeDocuments {

    private static final Logger LOG = LoggerFactory.getLogger(SafeDocuments.class);

    /** 入れ子の深さの上限（ルートの対応表か並びを 1 段とする）。 */
    public static final int MAX_DEPTH = 64;

    private static final StreamReadConstraints CONSTRAINTS = StreamReadConstraints.builder()
            .maxNestingDepth(MAX_DEPTH)
            .maxStringLength(InputText.MAX_BYTES)
            .maxDocumentLength(InputText.MAX_BYTES)
            .build();

    /** 既定の 3,145,728 文字では 3 MB を超える YAML が止まるため、本文の上限（10 MB）まで読めるようにする。 */
    private static final LoadSettings YAML_LOAD_SETTINGS =
            LoadSettings.builder().setCodePointLimit(InputText.MAX_BYTES).build();

    private static final CheckingYamlFactory YAML_FACTORY = new CheckingYamlFactory(YAMLFactory.builder()
            .loadSettings(YAML_LOAD_SETTINGS)
            .streamReadConstraints(CONSTRAINTS)
            // 重複キーは段2で自前で集める（Jackson に任せると最初の1つで止まり、ほかの誤りを集められない）
            .disable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build());

    private static final JsonFactory JSON_FACTORY = JsonFactory.builder()
            .streamReadConstraints(CONSTRAINTS)
            .disable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private static final CsvFactory CSV_FACTORY = CsvFactory.builder()
            .enable(CsvReadFeature.WRAP_AS_ARRAY)
            .disable(CsvReadFeature.ALLOW_TRAILING_COMMA)
            .streamReadConstraints(CONSTRAINTS)
            .build();

    /** ファイルの形式。 */
    public enum Format {
        /** YAML（.yaml・.yml）。 */
        YAML,
        /** JSON（.json）。 */
        JSON,
        /** CSV（.csv）。 */
        CSV;

        /**
         * 拡張子から形式を決める（大文字と小文字を区別しない）。
         *
         * @param path ファイル
         * @return 形式（知らない拡張子なら空）
         */
        public static Optional<Format> of(Path path) {
            Path name = path.getFileName();
            String lower = name == null ? "" : name.toString().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".yaml") || lower.endsWith(".yml")) {
                return Optional.of(YAML);
            }
            if (lower.endsWith(".json")) {
                return Optional.of(JSON);
            }
            if (lower.endsWith(".csv")) {
                return Optional.of(CSV);
            }
            return Optional.empty();
        }
    }

    /**
     * YAML か JSON を読んだ結果。
     *
     * @param file 読んだファイル
     * @param root ルートの節（空の文書、または構文の誤りでルートを作れなかったときは null）
     * @param problems 段1・段2で見つけた誤り（なければ空）
     */
    public record Document(Path file, @Nullable DocumentNode root, List<InputProblem> problems) {
        public Document {
            Objects.requireNonNull(file, "file");
            problems = List.copyOf(problems);
        }
    }

    /**
     * CSV の1行。
     *
     * @param line その行が始まるファイルの行（1 から）
     * @param cells 列の値
     */
    public record CsvRow(int line, List<String> cells) {
        public CsvRow {
            cells = List.copyOf(cells);
        }
    }

    /**
     * CSV を読んだ結果。
     *
     * @param file 読んだファイル
     * @param rows 行（見出しの行を含む、書かれた順）
     * @param problems 構文の誤り（なければ空）
     */
    public record CsvDocument(Path file, List<CsvRow> rows, List<InputProblem> problems) {
        public CsvDocument {
            Objects.requireNonNull(file, "file");
            rows = List.copyOf(rows);
            problems = List.copyOf(problems);
        }
    }

    private SafeDocuments() {}

    /**
     * YAML か JSON を位置つきの木として読む。
     *
     * @param path ファイル
     * @param item 誤りの表示に使う項目の名前（例：{@code --entrypoints}）
     * @param format 形式（YAML か JSON）
     * @return 木と誤り
     * @throws cherry.fsa.core.FsaInputException ファイルがない・通常のファイルでない・10 MB を超える・UTF-8 でないとき
     */
    public static Document readTree(Path path, String item, Format format) {
        if (format == Format.CSV) {
            throw new IllegalArgumentException("use readCsv for CSV");
        }
        String text = InputText.readUtf8(path, item);
        TreeReader reader = new TreeReader(path, format);
        DocumentNode root = reader.read(text);
        LOG.debug("read {} as {} with {} problems", path, format, reader.problems.size());
        return new Document(path, root, reader.problems);
    }

    /**
     * CSV を行と列として読む（RFC 4180 の引用の規則。値の中の改行を含む）。
     *
     * @param path ファイル
     * @param item 誤りの表示に使う項目の名前
     * @return 行と誤り
     * @throws cherry.fsa.core.FsaInputException ファイルがない・通常のファイルでない・10 MB を超える・UTF-8 でないとき
     */
    public static CsvDocument readCsv(Path path, String item) {
        String text = InputText.readUtf8(path, item);
        List<CsvRow> rows = new ArrayList<>();
        List<InputProblem> problems = new ArrayList<>();
        try (JsonParser parser = CSV_FACTORY.createParser(ObjectReadContext.empty(), new StringReader(text))) {
            // WRAP_AS_ARRAY では、全体が1つの並び、その中の各行が並びになる
            JsonToken token = parser.nextToken();
            while (token != null && (token = parser.nextToken()) == JsonToken.START_ARRAY) {
                Integer line = null;
                List<String> cells = new ArrayList<>();
                while ((token = parser.nextToken()) != JsonToken.END_ARRAY && token != null) {
                    if (line == null) {
                        line = lineOf(parser.currentTokenLocation());
                    }
                    String value = parser.getString();
                    cells.add(value == null ? "" : value);
                }
                rows.add(new CsvRow(line == null ? lineOf(parser.currentTokenLocation()) : line, cells));
            }
        } catch (JacksonException e) {
            problems.add(new InputProblem(
                    path,
                    lineOf(e.getLocation()),
                    null,
                    "CSV として読めません（" + DisplayText.quote(e.getOriginalMessage()) + "）。",
                    "CSV の書き方（カンマ・二重引用符の閉じ忘れ）を確かめてください。"));
        }
        return new CsvDocument(path, rows, problems);
    }

    private static int lineOf(@Nullable TokenStreamLocation location) {
        return location != null && location.getLineNr() > 0 ? location.getLineNr() : 1;
    }

    /** YAML・JSON の字句から木を組み立て、誤りを集める。 */
    private static final class TreeReader {

        private final Path path;
        private final Format format;
        private final List<InputProblem> problems = new ArrayList<>();
        private boolean secondDocumentReported;
        private int documents;

        TreeReader(Path path, Format format) {
            this.path = path;
            this.format = format;
        }

        /** 木を組み立てる。空の文書と、読めなかった文書（誤りを足してある）は null。 */
        @Nullable
        DocumentNode read(String text) {
            try (JsonParser parser = createParser(text)) {
                JsonToken token = parser.nextToken();
                if (token == null) {
                    return null;
                }
                DocumentNode root = readValue(parser, token, "");
                if (parser.nextToken() != null) {
                    secondDocument(lineOf(parser.currentTokenLocation()));
                }
                return root;
            } catch (StreamConstraintsException e) {
                add(
                        lineOf(e.getLocation()),
                        null,
                        "入れ子が深すぎるか、値が長すぎます（入れ子は " + MAX_DEPTH + " 段まで）。",
                        "入れ子を浅くし、値を短くしてください。");
                return null;
            } catch (JacksonException e) {
                String name = format == Format.YAML ? "YAML" : "JSON";
                add(
                        lineOf(e.getLocation()),
                        null,
                        name + " として読めません（" + DisplayText.quote(e.getOriginalMessage()) + "）。",
                        format == Format.YAML
                                ? "YAML の書き方（字下げ・コロン・ハイフン・引用符）を確かめてください。"
                                : "JSON の書き方（括弧・カンマ・引用符）を確かめてください。");
                return null;
            }
        }

        private JsonParser createParser(String text) {
            if (format == Format.YAML) {
                CheckingYamlParser parser = (CheckingYamlParser)
                        YAML_FACTORY.createParser(ObjectReadContext.empty(), new StringReader(text));
                parser.listener = this::inspect;
                return parser;
            }
            return JSON_FACTORY.createParser(ObjectReadContext.empty(), new StringReader(text));
        }

        /** YAML の字句の出来事を確かめる（段1）。 */
        private void inspect(Event event) {
            int line = event.getStartMark().map(m -> m.getLine() + 1).orElse(1);
            if (event instanceof AliasEvent alias) {
                String name = alias.getAlias().getValue();
                add(line, null, "別名（*" + DisplayText.quote(name) + "）は使えません。", "* で始まる別名を消し、値をそのまま書いてください。");
                return;
            }
            if (event instanceof NodeEvent node && node.getAnchor().isPresent()) {
                add(
                        line,
                        null,
                        "アンカー（&" + DisplayText.quote(node.getAnchor().get().getValue()) + "）は使えません。",
                        "& で始まるアンカーを消し、値をそのまま書いてください。");
            }
            Optional<String> tag = Optional.empty();
            if (event instanceof ScalarEvent scalar) {
                tag = scalar.getTag();
            } else if (event instanceof CollectionStartEvent collection) {
                tag = collection.getTag();
            }
            if (tag.isPresent()) {
                add(
                        line,
                        null,
                        "型の指定（タグ「" + DisplayText.quote(tag.get()) + "」）は使えません。",
                        "! や !! で始まる型の指定を消し、文字列・並び・対応表だけで書いてください。");
            }
            if (event instanceof DocumentStartEvent) {
                documents++;
                if (documents > 1) {
                    secondDocument(line);
                }
            }
        }

        private void secondDocument(int line) {
            if (secondDocumentReported) {
                return;
            }
            secondDocumentReported = true;
            add(line, null, "2つめの文書（--- の後の文書など）があります。", "1つのファイルには1つの文書だけを書いてください。");
        }

        /** 入れ子の深さは Jackson の StreamReadConstraints（{@value #MAX_DEPTH} 段）が確かめる。 */
        private DocumentNode readValue(JsonParser parser, JsonToken token, String itemPath) {
            TokenStreamLocation location = parser.currentTokenLocation();
            int line = lineOf(location);
            int column = Math.max(1, location.getColumnNr());
            return switch (token) {
                case START_OBJECT -> readObject(parser, itemPath, line, column);
                case START_ARRAY -> readArray(parser, itemPath, line, column);
                case VALUE_NUMBER_INT, VALUE_NUMBER_FLOAT ->
                    new DocumentNode.ScalarNode(line, column, DocumentNode.ScalarType.NUMBER, text(parser));
                case VALUE_TRUE, VALUE_FALSE ->
                    new DocumentNode.ScalarNode(line, column, DocumentNode.ScalarType.BOOLEAN, text(parser));
                case VALUE_NULL -> new DocumentNode.ScalarNode(line, column, DocumentNode.ScalarType.NULL, "");
                // VALUE_STRING と、埋め込みの値（YAML の !!binary など。タグとして段1で誤りにしてある）は文字列にする
                default -> new DocumentNode.ScalarNode(line, column, DocumentNode.ScalarType.STRING, text(parser));
            };
        }

        private DocumentNode readObject(JsonParser parser, String itemPath, int line, int column) {
            List<DocumentNode.Field> fields = new ArrayList<>();
            Set<String> names = new HashSet<>();
            JsonToken token;
            while ((token = parser.nextToken()) != JsonToken.END_OBJECT) {
                if (token != JsonToken.PROPERTY_NAME) {
                    throw new IllegalStateException("expected a property name but got " + token);
                }
                String name = parser.currentName();
                TokenStreamLocation nameLocation = parser.currentTokenLocation();
                int nameLine = lineOf(nameLocation);
                String childPath = itemPath.isEmpty() ? name : itemPath + "." + name;
                DocumentNode value = readValue(parser, parser.nextToken(), childPath);
                if (name.equals("<<")) {
                    add(nameLine, DisplayText.quote(childPath), "マージキー（<<）は使えません。", "<< を消し、項目をそのまま書いてください。");
                } else if (!names.add(name)) {
                    add(
                            nameLine,
                            DisplayText.quote(childPath),
                            "キー「" + DisplayText.quote(name) + "」が重複しています。",
                            "同じ対応表の中で、同じキーは1回だけ書いてください。");
                } else {
                    fields.add(new DocumentNode.Field(name, nameLine, Math.max(1, nameLocation.getColumnNr()), value));
                }
            }
            return new DocumentNode.ObjectNode(line, column, fields);
        }

        private DocumentNode readArray(JsonParser parser, String itemPath, int line, int column) {
            List<DocumentNode> items = new ArrayList<>();
            JsonToken token;
            while ((token = parser.nextToken()) != JsonToken.END_ARRAY) {
                items.add(readValue(parser, token, itemPath + "[" + items.size() + "]"));
            }
            return new DocumentNode.ArrayNode(line, column, items);
        }

        private static String text(JsonParser parser) {
            String text = parser.getString();
            return text == null ? "" : text;
        }

        private void add(int line, @Nullable String item, String reason, String fix) {
            problems.add(new InputProblem(path, line, item, reason, fix));
        }
    }

    /** 字句の出来事を1つずつ見せる YAML の読み込み（Composer を使わない Jackson 3 の YAMLParser に、出来事の確かめを足す）。 */
    private static final class CheckingYamlFactory extends YAMLFactory {

        private static final long serialVersionUID = 1L;

        CheckingYamlFactory(YAMLFactory base) {
            super(base);
        }

        @Override
        protected YAMLParser _createParser(ObjectReadContext readCtxt, IOContext ioCtxt, Reader r) {
            return new CheckingYamlParser(
                    readCtxt,
                    ioCtxt,
                    _getBufferRecycler(),
                    readCtxt.getStreamReadFeatures(_streamReadFeatures),
                    readCtxt.getFormatReadFeatures(_formatReadFeatures),
                    _loadSettings,
                    r);
        }
    }

    /** 出来事を受け取る側に渡す YAMLParser。 */
    private static final class CheckingYamlParser extends YAMLParser {

        /** 出来事を受け取る側（作った後で TreeReader が入れる。入れる前は渡さない）。 */
        private @Nullable Consumer<Event> listener;

        CheckingYamlParser(
                ObjectReadContext readCtxt,
                IOContext ioCtxt,
                tools.jackson.core.util.BufferRecycler br,
                int streamReadFeatures,
                int formatFeatures,
                LoadSettings loadSettings,
                Reader reader) {
            super(readCtxt, ioCtxt, br, streamReadFeatures, formatFeatures, loadSettings, reader);
        }

        @Override
        protected Event nextEvent() {
            Event event = super.nextEvent();
            if (event != null && listener != null) {
                listener.accept(event);
            }
            return event;
        }
    }
}
