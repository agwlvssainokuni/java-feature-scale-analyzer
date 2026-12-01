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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.run.EffectiveSettings.ValueSource;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonEncoding;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.ObjectWriteContext;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;

/**
 * 中間データ（E5）の書き出し（BR7.2、security-design.md 2・3）。
 *
 * <p>JSON Lines は Jackson の {@link JsonGenerator} で1件ずつ書き、キーは E5 に書いた列の順に1つずつ明示して書く（record をそのまま渡さない）。文字コードは UTF-8、改行は
 * LF。ファイルは固定の名前だけを {@code CREATE_NEW} で作る（値をファイルの名前に使わない。NFR5.7）。
 */
final class IntermediateRecordWriter {

    /** 中間データのディレクトリの名前。 */
    static final String DIRECTORY = "intermediate";

    static final String RUN_JSON = "run.json";
    static final String FEATURES = "features.jsonl";
    static final String PLATFORM_RULES = "platform-rules.jsonl";
    static final String FILES = "files.jsonl";
    static final String TYPES = "types.jsonl";
    static final String METHODS = "methods.jsonl";
    static final String CALLSITES = "callsites.jsonl";
    static final String UNRESOLVED = "unresolved.jsonl";
    static final String REACH = "reach.jsonl";
    static final String DIAGNOSTICS = "diagnostics.jsonl";

    /** 中間データの形式の版（E5。互換のない変更で大きい方の番号を上げる）。 */
    static final String SCHEMA_VERSION = "1.0";

    private static final JsonFactory COMPACT = JsonFactory.builder()
            .rootValueSeparator("")
            .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
            .build();

    private static final DefaultIndenter LF_INDENTER = new DefaultIndenter("  ", "\n");

    private static final ObjectWriter PRETTY = JsonMapper.shared()
            .writer()
            .with(new DefaultPrettyPrinter().withObjectIndenter(LF_INDENTER).withArrayIndenter(LF_INDENTER))
            .with(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN);

    private IntermediateRecordWriter() {}

    /** 1行に1つの JSON を書く出力。 */
    static final class JsonLines implements AutoCloseable {

        private final Path path;
        private final JsonGenerator generator;

        private JsonLines(Path path, JsonGenerator generator) {
            this.path = path;
            this.generator = generator;
        }

        /**
         * 1件を書く（終わりに LF）。
         *
         * @param record 1件の中身を書く処理（オブジェクトの開始と終了はこのメソッドが書く）
         */
        void write(RecordBody record) {
            try {
                generator.writeStartObject();
                record.write(generator);
                generator.writeEndObject();
                generator.writeRaw('\n');
            } catch (JacksonException e) {
                throw new FsaInternalException("cannot write " + path + ": " + e.getOriginalMessage(), e);
            }
        }

        @Override
        public void close() {
            try {
                generator.close();
            } catch (JacksonException e) {
                throw new FsaInternalException("cannot write " + path + ": " + e.getOriginalMessage(), e);
            }
        }
    }

    /** 1件の中身を書く処理。 */
    @FunctionalInterface
    interface RecordBody {
        void write(JsonGenerator generator);
    }

    /**
     * 新しいファイルに JSON Lines を書き始める（同じ名前があれば内部の誤り）。
     *
     * @param path ファイル
     * @return 出力
     */
    static JsonLines create(Path path) {
        return new JsonLines(
                path, COMPACT.createGenerator(ObjectWriteContext.empty(), open(path, false), JsonEncoding.UTF8));
    }

    /**
     * 既にある JSON Lines に足して書く（diagnostics.jsonl の③の段階の追記。security-design.md 3）。
     *
     * @param path ファイル（なければ内部の誤り）
     * @return 出力
     */
    static JsonLines append(Path path) {
        return new JsonLines(
                path, COMPACT.createGenerator(ObjectWriteContext.empty(), open(path, true), JsonEncoding.UTF8));
    }

    /**
     * 新しいファイルに、字下げつきの1つの JSON を書く（run.json。終わりに LF）。
     *
     * @param path ファイル
     * @param body 中身を書く処理（オブジェクトの開始と終了はこのメソッドが書く）
     */
    static void writePretty(Path path, RecordBody body) {
        try (OutputStream out = open(path, false);
                JsonGenerator generator = PRETTY.createGenerator(out, JsonEncoding.UTF8)) {
            generator.writeStartObject();
            body.write(generator);
            generator.writeEndObject();
            generator.writeRaw('\n');
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + path + ": " + e.getMessage(), e);
        }
    }

    private static OutputStream open(Path path, boolean append) {
        OpenOption[] options = append
                ? new OpenOption[] {StandardOpenOption.WRITE, StandardOpenOption.APPEND}
                : new OpenOption[] {StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE};
        try {
            return new BufferedOutputStream(Files.newOutputStream(path, options), 64 * 1024);
        } catch (FileAlreadyExistsException e) {
            throw new FsaInternalException("a file already exists in the run directory: " + path, e);
        } catch (IOException e) {
            throw new FsaInternalException("cannot write " + path + ": " + e, e);
        }
    }

    // ---- 値の書き方 ----

    /** 行数の組（{@code {code, comment, blank}}）。 */
    static void counts(JsonGenerator g, String name, LineCounts counts) {
        g.writeObjectPropertyStart(name);
        g.writeNumberProperty("code", counts.code());
        g.writeNumberProperty("comment", counts.comment());
        g.writeNumberProperty("blank", counts.blank());
        g.writeEndObject();
    }

    /** 文字列の並び。 */
    static void strings(JsonGenerator g, String name, List<String> values) {
        g.writeArrayPropertyStart(name);
        for (String value : values) {
            g.writeString(value);
        }
        g.writeEndArray();
    }

    /** シグネチャの並び。 */
    static void signatures(JsonGenerator g, String name, List<MethodSignature> values) {
        g.writeArrayPropertyStart(name);
        for (MethodSignature value : values) {
            g.writeString(value.text());
        }
        g.writeEndArray();
    }

    /** 文字列か null。 */
    static void stringOrNull(JsonGenerator g, String name, @Nullable String value) {
        if (value == null) {
            g.writeNullProperty(name);
        } else {
            g.writeStringProperty(name, value);
        }
    }

    /** パスか null（設定の中だけで使う。OS の書き方のまま）。 */
    static void pathOrNull(JsonGenerator g, String name, @Nullable Path value) {
        stringOrNull(g, name, value == null ? null : value.toString());
    }

    /** すべてのレコードの先頭の runId と rulesetVersion（BR7.2）。 */
    static void head(JsonGenerator g, String runId, String rulesetVersion) {
        g.writeStringProperty("runId", runId);
        g.writeStringProperty("rulesetVersion", rulesetVersion);
    }

    /** 診断の1件（E5 の diagnostics.jsonl）。 */
    static void diagnostic(JsonGenerator g, String runId, String rulesetVersion, Diagnostic diagnostic) {
        head(g, runId, rulesetVersion);
        g.writeStringProperty("severity", diagnostic.severity().name());
        g.writeStringProperty("kind", diagnostic.kind().name());
        stringOrNull(g, "relativePath", diagnostic.relativePath());
        if (diagnostic.line() == null) {
            g.writeNullProperty("line");
        } else {
            g.writeNumberProperty("line", diagnostic.line().intValue());
        }
        g.writeStringProperty("message", diagnostic.message());
    }

    /** run.json の中身（E5。キーの順も E5 のとおり）。 */
    static void runJson(JsonGenerator g, Run run, String entrypointDefinitionDigest) {
        EffectiveSettings s = run.settings();
        g.writeStringProperty("schemaVersion", SCHEMA_VERSION);
        g.writeStringProperty("runId", run.runId());
        g.writeStringProperty("rulesetVersion", run.rulesetVersion());
        g.writeStringProperty("toolVersion", run.toolVersion());
        g.writeStringProperty("startedAt", run.startedAt().toString());
        stringOrNull(g, "sourceRunId", run.sourceRunId());
        g.writeObjectPropertyStart("settings");
        g.writeStringProperty("command", commandName(s.command()));
        pathOrNull(g, "projectRoot", s.projectRoot());
        pathOrNull(g, "entrypoints", s.entrypointsPath());
        pathOrNull(g, "platform", s.platformPath());
        pathOrNull(g, "config", s.configPath());
        pathOrNull(g, "outputDir", s.outputDir());
        strings(g, "format", List.copyOf(s.formats()));
        g.writeStringProperty("allocation", s.allocationMode().name());
        g.writeStringProperty("rulesetVersion", s.rulesetVersion());
        g.writeStringProperty("lang", s.reportLanguage());
        g.writeBooleanProperty("includeTests", s.includeTests());
        strings(g, "modules", s.modules());
        strings(g, "excludeModules", s.excludeModules());
        strings(g, "exclude", s.exclude());
        strings(g, "classpath", s.classpath().stream().map(Path::toString).toList());
        g.writeObjectPropertyStart("sourceOfEachValue");
        for (Map.Entry<String, ValueSource> entry : s.sourceOfEachValue().entrySet()) {
            g.writeStringProperty(entry.getKey(), sourceName(entry.getValue()));
        }
        g.writeEndObject();
        g.writeEndObject();
        g.writeStringProperty("entrypointDefinitionDigest", entrypointDefinitionDigest);
    }

    /** サブコマンドの名前（E1 の書き方）。 */
    static String commandName(EffectiveSettings.Command command) {
        return command.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** 値の出どころの名前（E5 の {@code argument|config|default|sourceRun}）。 */
    static String sourceName(ValueSource source) {
        return switch (source) {
            case ARGUMENT -> "argument";
            case CONFIG -> "config";
            case DEFAULT -> "default";
            case SOURCE_RUN -> "sourceRun";
        };
    }
}
