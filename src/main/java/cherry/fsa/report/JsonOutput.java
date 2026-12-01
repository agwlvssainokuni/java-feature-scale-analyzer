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
package cherry.fsa.report;

import cherry.fsa.allocation.AllocationResult;
import cherry.fsa.allocation.FeatureTotals;
import cherry.fsa.allocation.Reconciliation.DisplayRoundingNote;
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineCounts;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Objects;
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
 * json・jsonl の書き出しの共通の部分（security-design.md 2・5）。Jackson の {@link JsonGenerator} で1件ずつ書き（文字列をつながない）、UTF-8・LF。
 */
final class JsonOutput {

    /** JSON Lines を書くための設定（ルートの値の間に区切りを入れず、各行の終わりに LF を書く）。 */
    private static final JsonFactory COMPACT = JsonFactory.builder()
            .rootValueSeparator("")
            .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN)
            .build();

    private static final DefaultIndenter LF_INDENTER = new DefaultIndenter("  ", "\n");

    private static final ObjectWriter PRETTY = JsonMapper.shared()
            .writer()
            .with(new DefaultPrettyPrinter().withObjectIndenter(LF_INDENTER).withArrayIndenter(LF_INDENTER))
            .with(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN);

    private JsonOutput() {}

    /**
     * 新しいファイルを開く（同じ名前があれば内部の誤り）。
     *
     * @param path ファイル（実行のディレクトリの下の固定の名前）
     * @return 出力
     */
    static OutputStream open(Path path) {
        try {
            return new BufferedOutputStream(
                    Files.newOutputStream(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE), 64 * 1024);
        } catch (FileAlreadyExistsException e) {
            throw new FsaInternalException("a file already exists in the run directory: " + path, e);
        } catch (IOException e) {
            throw new FsaInternalException("cannot write " + path + ": " + e, e);
        }
    }

    /** JSON Lines の出力を作る。 */
    static JsonGenerator compact(OutputStream out) {
        return COMPACT.createGenerator(ObjectWriteContext.empty(), out, JsonEncoding.UTF8);
    }

    /** 字下げつきの1つの JSON の出力を作る。 */
    static JsonGenerator pretty(OutputStream out) {
        return PRETTY.createGenerator(out, JsonEncoding.UTF8);
    }

    /**
     * 行の値を、行のキーの順に書く。
     *
     * @param g 出力
     * @param row 行（{@link ReportRows} が作ったもの）
     */
    static void row(JsonGenerator g, Map<String, Object> row) {
        g.writeStartObject();
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            value(g, entry.getKey(), entry.getValue());
        }
        g.writeEndObject();
    }

    private static void value(JsonGenerator g, String name, Object value) {
        switch (value) {
            case null -> g.writeNullProperty(name);
            case String text -> g.writeStringProperty(name, text);
            case Fraction fraction -> g.writeStringProperty(name, fraction.toString());
            case BigDecimal decimal -> g.writeNumberProperty(name, decimal);
            case Long number -> g.writeNumberProperty(name, number.longValue());
            default -> throw new FsaInternalException("unexpected value type in a report row: " + value.getClass());
        }
    }

    /**
     * 総量の整合の中身（reconciliation.json と result.json の reconciliation。E6）。
     *
     * @param g 出力（オブジェクトの中にいること）
     * @param model レポートの入力
     */
    static void reconciliationBody(JsonGenerator g, ReportModel model) {
        AllocationResult result = model.allocation();
        g.writeStringProperty("runId", model.runId());
        g.writeStringProperty("status", result.reconciliation().status().name());
        LineCounts grand = result.grandTotals();
        g.writeObjectPropertyStart("grandTotals");
        g.writeNumberProperty("code", grand.code());
        g.writeNumberProperty("comment", grand.comment());
        g.writeNumberProperty("blank", grand.blank());
        g.writeEndObject();
        g.writeArrayPropertyStart("sumOfTargets");
        for (Map.Entry<String, FeatureTotals> entry : result.perFeature().entrySet()) {
            target(g, AllocationTarget.feature(entry.getKey()), entry.getValue().total());
        }
        for (Map.Entry<Bucket, FractionalCounts> entry :
                ReportRows.buckets(result).entrySet()) {
            target(g, AllocationTarget.bucket(entry.getKey()), entry.getValue());
        }
        g.writeEndArray();
        fractions(g, "diff", result.reconciliation().diff());
        g.writeArrayPropertyStart("displayRoundingNotes");
        for (DisplayRoundingNote note : result.reconciliation().displayRoundingNotes()) {
            g.writeStartObject();
            g.writeStringProperty("lineClass", note.lineClass().name());
            g.writeNumberProperty("displayedSum", note.displayedSum());
            g.writeNumberProperty("total", note.total());
            g.writeNumberProperty("diff", note.diff());
            g.writeEndObject();
        }
        g.writeEndArray();
    }

    private static void target(JsonGenerator g, AllocationTarget target, FractionalCounts counts) {
        g.writeStartObject();
        g.writeStringProperty("target", target.kind().name());
        if (target.isFeature()) {
            g.writeStringProperty("featureId", target.featureId());
            g.writeNullProperty("bucket");
        } else {
            g.writeNullProperty("featureId");
            // 機能でない行き先は必ず枠を持つ（AllocationTarget のコンストラクタが確かめる）
            g.writeStringProperty(
                    "bucket", Objects.requireNonNull(target.bucket()).name());
        }
        g.writeStringProperty("code", counts.code().toString());
        g.writeStringProperty("comment", counts.comment().toString());
        g.writeStringProperty("blank", counts.blank().toString());
        g.writeEndObject();
    }

    private static void fractions(JsonGenerator g, String name, FractionalCounts counts) {
        g.writeObjectPropertyStart(name);
        g.writeStringProperty("code", counts.code().toString());
        g.writeStringProperty("comment", counts.comment().toString());
        g.writeStringProperty("blank", counts.blank().toString());
        g.writeEndObject();
    }
}
