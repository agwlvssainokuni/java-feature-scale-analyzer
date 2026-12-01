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

import cherry.fsa.allocation.AllocationShare;
import cherry.fsa.allocation.FeatureTotals;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.SequenceWriter;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvSchema;
import tools.jackson.dataformat.csv.CsvWriteFeature;

/**
 * csv の結果（E6 の result/features.csv・buckets.csv・shares.csv。BR8.2、FR5.4）。
 *
 * <p>jackson-dataformat-csv で、列を決めたスキーマ（見出しつき）で1行ずつ書く。引用は RFC 4180（カンマ・引用符・改行を含む値は二重引用符で囲む）、文字コードは UTF-8（BOM
 * なし）、改行は LF。文字列の列の値だけを {@link CsvFormulaGuard} に通す。
 */
final class CsvReportWriter {

    static final String FEATURES = "features.csv";
    static final String BUCKETS = "buckets.csv";
    static final String SHARES = "shares.csv";

    private static final CsvMapper MAPPER =
            CsvMapper.builder().enable(CsvWriteFeature.STRICT_CHECK_FOR_QUOTING).build();

    /**
     * 書いた結果。
     *
     * @param files 書いたファイル
     * @param formulaGuarded {@code '} を付けた値があったか
     */
    record Written(List<Path> files, boolean formulaGuarded) {}

    private CsvReportWriter() {}

    /**
     * 3つのファイルを書く。
     *
     * @param model レポートの入力
     * @param resultDirectory result/ のディレクトリ
     * @return 書いた結果
     */
    static Written write(ReportModel model, Path resultDirectory) {
        CsvFormulaGuard guard = new CsvFormulaGuard();
        Path features = resultDirectory.resolve(FEATURES);
        try (Csv csv = new Csv(features, ReportRows.FEATURE_COLUMNS)) {
            for (FeatureTotals totals : model.allocation().perFeature().values()) {
                csv.write(ReportRows.feature(model, totals, false), guard);
            }
        }
        Path buckets = resultDirectory.resolve(BUCKETS);
        try (Csv csv = new Csv(buckets, ReportRows.BUCKET_COLUMNS)) {
            for (Map.Entry<Bucket, FractionalCounts> entry :
                    ReportRows.buckets(model.allocation()).entrySet()) {
                csv.write(ReportRows.bucket(model, entry.getKey(), entry.getValue()), guard);
            }
        }
        Path shares = resultDirectory.resolve(SHARES);
        try (Csv csv = new Csv(shares, ReportRows.SHARE_COLUMNS)) {
            for (AllocationShare share : model.allocation().shares()) {
                csv.write(ReportRows.share(model, share), guard);
            }
        }
        return new Written(List.of(features, buckets, shares), guard.guarded());
    }

    /** 1つの csv のファイル。 */
    private static final class Csv implements AutoCloseable {
        private final Path path;
        private final Writer writer;
        private final SequenceWriter rows;

        Csv(Path path, List<String> columns) {
            this.path = path;
            CsvSchema.Builder schema = CsvSchema.builder().setUseHeader(true).setLineSeparator("\n");
            for (String column : columns) {
                schema.addColumn(column);
            }
            OutputStream out = JsonOutput.open(path);
            this.writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            try {
                this.rows = MAPPER.writer(schema.build()).writeValues(writer);
            } catch (JacksonException e) {
                throw new FsaInternalException("cannot write " + path + ": " + e.getMessage(), e);
            }
        }

        void write(Map<String, Object> row, CsvFormulaGuard guard) {
            Map<String, String> cells = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                cells.put(entry.getKey(), cell(entry.getValue(), guard));
            }
            try {
                rows.write(cells);
            } catch (JacksonException e) {
                throw new FsaInternalException("cannot write " + path + ": " + e.getMessage(), e);
            }
        }

        private static String cell(Object value, CsvFormulaGuard guard) {
            return switch (value) {
                case null -> "";
                // null でない値を守った結果は null にならない（guard は null だけを null のまま返す）
                case String text -> Objects.requireNonNull(guard.guard(text));
                case Fraction fraction -> fraction.toString();
                case BigDecimal decimal -> decimal.toPlainString();
                case Long number -> number.toString();
                default -> throw new FsaInternalException("unexpected value type in a report row: " + value.getClass());
            };
        }

        @Override
        public void close() {
            try {
                rows.close();
                writer.close();
            } catch (IOException | JacksonException e) {
                throw new FsaInternalException("cannot write " + path + ": " + e.getMessage(), e);
            }
        }
    }
}
