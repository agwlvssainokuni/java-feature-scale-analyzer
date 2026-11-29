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
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;

/** jsonl の結果（E6 の result/features.jsonl・buckets.jsonl・shares.jsonl。BR8.1）。1行ずつ流して書く。 */
final class JsonlReportWriter {

    static final String FEATURES = "features.jsonl";
    static final String BUCKETS = "buckets.jsonl";
    static final String SHARES = "shares.jsonl";

    private JsonlReportWriter() {}

    /**
     * 3つのファイルを書く。
     *
     * @param model レポートの入力
     * @param resultDirectory result/ のディレクトリ
     * @return 書いたファイル
     */
    static List<Path> write(ReportModel model, Path resultDirectory) {
        Path features = resultDirectory.resolve(FEATURES);
        try (OutputStream out = JsonOutput.open(features);
                JsonGenerator g = JsonOutput.compact(out)) {
            for (FeatureTotals totals : model.allocation().perFeature().values()) {
                line(g, ReportRows.feature(model, totals, true));
            }
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + features + ": " + e.getMessage(), e);
        }
        Path buckets = resultDirectory.resolve(BUCKETS);
        try (OutputStream out = JsonOutput.open(buckets);
                JsonGenerator g = JsonOutput.compact(out)) {
            for (Map.Entry<Bucket, FractionalCounts> entry :
                    ReportRows.buckets(model.allocation()).entrySet()) {
                line(g, ReportRows.bucket(model, entry.getKey(), entry.getValue()));
            }
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + buckets + ": " + e.getMessage(), e);
        }
        Path shares = resultDirectory.resolve(SHARES);
        try (OutputStream out = JsonOutput.open(shares);
                JsonGenerator g = JsonOutput.compact(out)) {
            for (AllocationShare share : model.allocation().shares()) {
                line(g, ReportRows.share(model, share));
            }
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + shares + ": " + e.getMessage(), e);
        }
        return List.of(features, buckets, shares);
    }

    private static void line(JsonGenerator g, Map<String, Object> row) {
        JsonOutput.row(g, row);
        g.writeRaw('\n');
    }
}
