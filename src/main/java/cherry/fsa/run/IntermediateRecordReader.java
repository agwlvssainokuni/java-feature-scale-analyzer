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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.InputProblem;
import cherry.fsa.core.InputText;
import cherry.fsa.core.LineCounts;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.ObjIntConsumer;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.ObjectReadContext;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;

/**
 * 中間データを、信頼できない入力として決まった項目の形にだけ読む（NFR10.9〜NFR10.11、security-design.md 4）。
 *
 * <p>行ごとに新しい Jackson の {@link JsonParser} を作り、木にせず、決まった項目を1つずつ読む（知らない項目は飛ばす）。多態の型の指定は使わない。行のバイト列は、まず
 * UTF-8 として厳密に文字列にしてから渡す（Jackson の文字コードの自動判別に頼らない）。同じキーの重複・ルートの値の後ろに残る字句は誤り。誤りはファイル・行・項目つきで集める（表示は最大
 * 20 件）。
 */
final class IntermediateRecordReader {

    /** 入れ子の深さの上限。 */
    static final int MAX_NESTING_DEPTH = 64;

    /** 誤りの直し方（中間データは手で直さず、作り直す）。 */
    static final String FIX = "analyze を実行し直して中間データを作り直し、その実行のディレクトリを --run-dir に指定してください。";

    private static final JsonFactory LINE_FACTORY = factory(BoundedLineReader.MAX_LINE_BYTES);

    private static final JsonFactory RUN_JSON_FACTORY = factory(InputText.MAX_BYTES);

    private static JsonFactory factory(int maxLength) {
        return JsonFactory.builder()
                .streamReadConstraints(StreamReadConstraints.builder()
                        .maxNestingDepth(MAX_NESTING_DEPTH)
                        .maxStringLength(maxLength)
                        .maxDocumentLength(maxLength)
                        .build())
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .build();
    }

    private IntermediateRecordReader() {}

    /** 項目の値の形。 */
    sealed interface FieldType permits Simple, Nested {}

    /** 決まった形の値。 */
    enum Simple implements FieldType {
        /** 文字列（null は不可）。 */
        STRING,
        /** 文字列か null。 */
        NULLABLE_STRING,
        /** 0 以上の整数。 */
        COUNT,
        /** 0 以上の整数か null。 */
        NULLABLE_COUNT,
        /** 真偽値。 */
        BOOLEAN,
        /** 文字列の並び。 */
        STRING_LIST,
        /** {@code {code, comment, blank}}（0 以上の整数）。 */
        LINE_COUNTS,
        /** 値がすべて文字列の対応表（キーの順を保つ）。 */
        STRING_MAP
    }

    /**
     * 決まった項目を持つ入れ子のオブジェクト。
     *
     * @param fields 項目と値の形
     */
    record Nested(Map<String, FieldType> fields) implements FieldType {}

    /** 1件のレコードの誤り（項目つき）。 */
    static final class RecordException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final @Nullable String item;
        private final @Nullable Integer line;

        RecordException(@Nullable String item, String reason) {
            this(item, reason, null);
        }

        RecordException(@Nullable String item, String reason, @Nullable Integer line) {
            super(reason);
            this.item = item;
            this.line = line;
        }

        @Nullable
        String item() {
            return item;
        }

        @Nullable
        Integer line() {
            return line;
        }
    }

    /** 読んだ値から1件のレコードを作る。 */
    @FunctionalInterface
    interface RecordFactory<T> {
        /**
         * レコードを作る。
         *
         * @param values 項目の値（書かれていた項目だけ。null の値は null として入る）
         * @return レコード
         * @throws RecordException 値が足りない・壊れているとき
         */
        T create(Map<String, Object> values);
    }

    /** 集めた誤り（表示は最大 20 件。それを超えた分は数だけ）。 */
    static final class Problems {
        private final List<InputProblem> shown = new ArrayList<>();
        private int total;

        void add(Path file, @Nullable Integer line, @Nullable String item, String reason) {
            total++;
            if (shown.size() < FsaInputException.MAX_REPORTED_PROBLEMS) {
                shown.add(new InputProblem(
                        file, line, item == null ? null : DisplayText.quote(item), DisplayText.quote(reason), FIX));
            }
        }

        boolean isEmpty() {
            return total == 0;
        }

        /** 誤りがあれば入力の誤りにする。 */
        void throwIfAny() {
            if (total > 0) {
                throw new FsaInputException(shown, total - shown.size());
            }
        }
    }

    /**
     * JSON Lines のファイルを1行ずつ読み、レコードを渡す。読めない行は誤りとして集めて続ける。
     *
     * @param file ファイル（--run-dir の下の固定の名前）
     * @param fields 項目と値の形
     * @param problems 誤りを集める入れ物
     * @param factory レコードの作り方
     * @param sink 読んだレコードと、その行番号を受け取る処理
     * @param <T> レコードの型
     */
    static <T> void forEach(
            Path file,
            Map<String, FieldType> fields,
            Problems problems,
            RecordFactory<T> factory,
            ObjIntConsumer<? super T> sink) {
        if (!Files.isRegularFile(file)) {
            problems.add(file, null, null, "中間データのファイルがありません。");
            return;
        }
        try (InputStream in = Files.newInputStream(file)) {
            BoundedLineReader reader = new BoundedLineReader(in, BoundedLineReader.MAX_LINE_BYTES);
            byte[] line;
            while ((line = reader.next()) != null) {
                if (isBlank(line)) {
                    continue;
                }
                try {
                    sink.accept(factory.create(parseLine(line, fields)), reader.lineNumber());
                } catch (RecordException e) {
                    // RecordException は必ず理由を持つ（コンストラクタの reason）
                    problems.add(file, reader.lineNumber(), e.item(), Objects.requireNonNull(e.getMessage()));
                }
            }
        } catch (BoundedLineReader.LineTooLongException e) {
            problems.add(
                    file, e.lineNumber(), null, "1行が上限（1 MB = " + BoundedLineReader.MAX_LINE_BYTES + " バイト）を超えています。");
        } catch (IOException e) {
            problems.add(file, null, null, "中間データのファイルを読めません（" + e.getClass().getSimpleName() + "）。");
        }
    }

    private static boolean isBlank(byte[] line) {
        for (byte b : line) {
            if (b != ' ' && b != '\t') {
                return false;
            }
        }
        return true;
    }

    /**
     * 1行を読む。
     *
     * @param bytes 行のバイト列
     * @param fields 項目と値の形
     * @return 項目の値
     * @throws RecordException UTF-8 でない・JSON のオブジェクトでない・値の形が違うとき
     */
    static Map<String, Object> parseLine(byte[] bytes, Map<String, FieldType> fields) {
        String text = decodeUtf8(bytes);
        try (JsonParser parser = LINE_FACTORY.createParser(ObjectReadContext.empty(), text)) {
            return parseRoot(parser, fields);
        } catch (JacksonException e) {
            throw new RecordException(null, "JSON として読めません（" + e.getOriginalMessage() + "）。");
        }
    }

    /**
     * run.json（1つの JSON。上限 10 MB）を読む。
     *
     * @param file run.json
     * @param fields 項目と値の形
     * @return 項目の値
     * @throws FsaInputException ファイルを読めないとき（InputText の誤り）
     * @throws RecordException JSON として読めない・値の形が違うとき（行つき）
     */
    static Map<String, Object> parseRunJson(Path file, Map<String, FieldType> fields) {
        String text = InputText.readUtf8(file, "--run-dir");
        try (JsonParser parser = RUN_JSON_FACTORY.createParser(ObjectReadContext.empty(), text)) {
            try {
                return parseRoot(parser, fields);
            } catch (RecordException e) {
                throw new RecordException(e.item(), Objects.requireNonNull(e.getMessage()), lineOf(parser));
            }
        } catch (JacksonException e) {
            Integer line =
                    e.getLocation() == null ? null : Math.max(1, e.getLocation().getLineNr());
            throw new RecordException(null, "JSON として読めません（" + e.getOriginalMessage() + "）。", line);
        }
    }

    private static @Nullable Integer lineOf(JsonParser parser) {
        int line = parser.currentLocation().getLineNr();
        return line < 1 ? null : line;
    }

    private static Map<String, Object> parseRoot(JsonParser parser, Map<String, FieldType> fields) {
        if (parser.nextToken() != JsonToken.START_OBJECT) {
            throw new RecordException(null, "JSON のオブジェクトではありません。");
        }
        Map<String, Object> values = readObject(parser, fields, "");
        if (parser.nextToken() != null) {
            throw new RecordException(null, "JSON のオブジェクトの後ろに余分な字句があります。");
        }
        return values;
    }

    /** 行のバイト列を UTF-8 として厳密に文字列にする（UTF-16・UTF-32 などは誤り）。 */
    static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new RecordException(null, "UTF-8 として読めないバイトがあります。");
        }
    }

    private static Map<String, Object> readObject(JsonParser parser, Map<String, FieldType> fields, String prefix) {
        Map<String, Object> values = new LinkedHashMap<>();
        JsonToken token;
        while ((token = parser.nextToken()) == JsonToken.PROPERTY_NAME) {
            String name = parser.currentName();
            JsonToken valueToken = parser.nextToken();
            FieldType type = fields.get(name);
            if (type == null) {
                // 知らない項目は無視する（E5 の reading：項目の追加は互換のある変更）
                parser.skipChildren();
                continue;
            }
            values.put(name, readValue(parser, valueToken, type, prefix + name));
        }
        if (token != JsonToken.END_OBJECT) {
            throw new RecordException(prefix.isEmpty() ? null : prefix, "オブジェクトの形が正しくありません。");
        }
        return values;
    }

    private static @Nullable Object readValue(JsonParser parser, JsonToken token, FieldType type, String item) {
        if (type instanceof Nested nested) {
            if (token != JsonToken.START_OBJECT) {
                throw new RecordException(item, item + " がオブジェクトではありません。");
            }
            return readObject(parser, nested.fields(), item + ".");
        }
        Simple simple = (Simple) type;
        return switch (simple) {
            case STRING -> {
                if (token != JsonToken.VALUE_STRING) {
                    throw new RecordException(item, item + " が文字列ではありません。");
                }
                yield parser.getString();
            }
            case NULLABLE_STRING -> {
                if (token == JsonToken.VALUE_NULL) {
                    yield null;
                }
                if (token != JsonToken.VALUE_STRING) {
                    throw new RecordException(item, item + " が文字列でも null でもありません。");
                }
                yield parser.getString();
            }
            case COUNT -> count(parser, token, item);
            case NULLABLE_COUNT -> token == JsonToken.VALUE_NULL ? null : count(parser, token, item);
            case BOOLEAN -> {
                if (token != JsonToken.VALUE_TRUE && token != JsonToken.VALUE_FALSE) {
                    throw new RecordException(item, item + " が true でも false でもありません。");
                }
                yield token == JsonToken.VALUE_TRUE;
            }
            case STRING_LIST -> {
                if (token != JsonToken.START_ARRAY) {
                    throw new RecordException(item, item + " が文字列の並びではありません。");
                }
                List<String> list = new ArrayList<>();
                JsonToken element;
                while ((element = parser.nextToken()) != JsonToken.END_ARRAY) {
                    if (element != JsonToken.VALUE_STRING) {
                        throw new RecordException(item, item + " が文字列の並びではありません。");
                    }
                    list.add(parser.getString());
                }
                yield Collections.unmodifiableList(list);
            }
            case LINE_COUNTS -> {
                if (token != JsonToken.START_OBJECT) {
                    throw new RecordException(item, item + " が行数の組ではありません。");
                }
                Map<String, Object> counts = readObject(parser, LINE_COUNTS_FIELDS, item + ".");
                yield new LineCounts(
                        requiredCount(counts, "code", item),
                        requiredCount(counts, "comment", item),
                        requiredCount(counts, "blank", item));
            }
            case STRING_MAP -> {
                if (token != JsonToken.START_OBJECT) {
                    throw new RecordException(item, item + " がオブジェクトではありません。");
                }
                Map<String, String> map = new LinkedHashMap<>();
                JsonToken key;
                while ((key = parser.nextToken()) == JsonToken.PROPERTY_NAME) {
                    String name = parser.currentName();
                    if (parser.nextToken() != JsonToken.VALUE_STRING) {
                        throw new RecordException(item + "." + name, item + "." + name + " が文字列ではありません。");
                    }
                    map.put(name, parser.getString());
                }
                if (key != JsonToken.END_OBJECT) {
                    throw new RecordException(item, "オブジェクトの形が正しくありません。");
                }
                yield Collections.unmodifiableMap(map);
            }
        };
    }

    private static final Map<String, FieldType> LINE_COUNTS_FIELDS =
            Map.of("code", Simple.COUNT, "comment", Simple.COUNT, "blank", Simple.COUNT);

    private static long count(JsonParser parser, JsonToken token, String item) {
        if (token != JsonToken.VALUE_NUMBER_INT) {
            throw new RecordException(item, item + " が整数ではありません。");
        }
        long value = parser.getLongValue();
        if (value < 0) {
            throw new RecordException(item, item + " が負の数です（" + value + "）。");
        }
        if (value > Integer.MAX_VALUE) {
            throw new RecordException(item, item + " が大きすぎます（" + value + "）。");
        }
        return value;
    }

    private static long requiredCount(Map<String, Object> values, String name, String item) {
        Object value = values.get(name);
        if (value == null) {
            throw new RecordException(item + "." + name, item + "." + name + " がありません。");
        }
        return (Long) value;
    }
}
