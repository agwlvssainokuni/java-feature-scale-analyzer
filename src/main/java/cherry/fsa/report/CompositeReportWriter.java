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

import cherry.fsa.core.FsaInternalException;
import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 選んだ形式だけを、共通の内部データ（ReportModel）から書く（BR8.1、E6）。
 *
 * <p>書く順：jsonl → json → csv → md、最後に result/reconciliation.json（形式によらず必ず書く。「結果が最後まで書けた」しるし。security-design.md 3）。md は csv の後に書き、csv
 * で {@code '} を付けたかを算出方法の節に書く。
 */
final class CompositeReportWriter implements ReportWriter {

    private static final Logger LOG = LoggerFactory.getLogger(CompositeReportWriter.class);

    /** 結果のディレクトリの名前。 */
    static final String RESULT_DIRECTORY = "result";

    private final MarkdownReportWriter markdown;

    CompositeReportWriter(Messages messages) {
        this.markdown = new MarkdownReportWriter(Objects.requireNonNull(messages, "messages"));
    }

    @Override
    public List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory) {
        Path resultDirectory = runDirectory.resolve(RESULT_DIRECTORY);
        try {
            Files.createDirectory(resultDirectory);
        } catch (FileAlreadyExistsException e) {
            throw new FsaInternalException("result directory already exists: " + resultDirectory, e);
        } catch (IOException e) {
            throw new FsaInternalException("cannot create " + resultDirectory + ": " + e, e);
        }
        List<Path> written = new ArrayList<>();
        if (formats.contains(Format.JSONL)) {
            written.addAll(JsonlReportWriter.write(model, resultDirectory));
        }
        if (formats.contains(Format.JSON)) {
            written.add(JsonReportWriter.write(model, resultDirectory));
        }
        ReportModel forMarkdown = model;
        if (formats.contains(Format.CSV)) {
            CsvReportWriter.Written csv = CsvReportWriter.write(model, resultDirectory);
            written.addAll(csv.files());
            forMarkdown = model.withCsvFormulaGuarded(csv.formulaGuarded());
        }
        if (formats.contains(Format.MD)) {
            written.add(markdown.write(forMarkdown, language, runDirectory));
        }
        written.add(JsonReportWriter.writeReconciliation(model, resultDirectory));
        LOG.debug("wrote {} result files to {}", written.size(), runDirectory);
        return List.copyOf(written);
    }
}
