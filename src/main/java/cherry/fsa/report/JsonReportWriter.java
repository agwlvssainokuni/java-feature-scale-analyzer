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
import java.util.Map;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;

/**
 * json の結果（E6 の result/result.json）と、形式によらず書く result/reconciliation.json（BR8.1）。
 *
 * <p>result.json は features・buckets・shares・reconciliation を1つの JSON にまとめたもの（字下げつき）。明細も1件ずつ流して書く。
 */
final class JsonReportWriter {

    static final String RESULT = "result.json";
    static final String RECONCILIATION = "reconciliation.json";

    private JsonReportWriter() {}

    /**
     * result.json を書く。
     *
     * @param model レポートの入力
     * @param resultDirectory result/ のディレクトリ
     * @return 書いたファイル
     */
    static Path write(ReportModel model, Path resultDirectory) {
        Path file = resultDirectory.resolve(RESULT);
        try (OutputStream out = JsonOutput.open(file);
                JsonGenerator g = JsonOutput.pretty(out)) {
            g.writeStartObject();
            g.writeStringProperty("runId", model.runId());
            g.writeStringProperty("rulesetVersion", model.rulesetVersion());
            g.writeStringProperty(
                    "allocationMode", model.allocation().allocationMode().name());
            g.writeArrayPropertyStart("features");
            for (FeatureTotals totals : model.allocation().perFeature().values()) {
                JsonOutput.row(g, ReportRows.feature(model, totals, true));
            }
            g.writeEndArray();
            g.writeArrayPropertyStart("buckets");
            for (Map.Entry<Bucket, FractionalCounts> entry :
                    ReportRows.buckets(model.allocation()).entrySet()) {
                JsonOutput.row(g, ReportRows.bucket(model, entry.getKey(), entry.getValue()));
            }
            g.writeEndArray();
            g.writeArrayPropertyStart("shares");
            for (AllocationShare share : model.allocation().shares()) {
                JsonOutput.row(g, ReportRows.share(model, share));
            }
            g.writeEndArray();
            g.writeObjectPropertyStart("reconciliation");
            JsonOutput.reconciliationBody(g, model);
            g.writeEndObject();
            g.writeEndObject();
            g.writeRaw('\n');
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + file + ": " + e.getMessage(), e);
        }
        return file;
    }

    /**
     * reconciliation.json を書く（形式によらず必ず、結果のファイルの最後に書く。security-design.md 3）。
     *
     * @param model レポートの入力
     * @param resultDirectory result/ のディレクトリ
     * @return 書いたファイル
     */
    static Path writeReconciliation(ReportModel model, Path resultDirectory) {
        Path file = resultDirectory.resolve(RECONCILIATION);
        try (OutputStream out = JsonOutput.open(file);
                JsonGenerator g = JsonOutput.pretty(out)) {
            g.writeStartObject();
            JsonOutput.reconciliationBody(g, model);
            g.writeEndObject();
            g.writeRaw('\n');
        } catch (IOException | JacksonException e) {
            throw new FsaInternalException("cannot write " + file + ": " + e.getMessage(), e);
        }
        return file;
    }
}
