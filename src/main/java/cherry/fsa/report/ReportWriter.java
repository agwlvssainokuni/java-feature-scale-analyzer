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

import cherry.fsa.messages.Language;
import cherry.fsa.messages.Messages;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** 結果の出力（C5、E6。rules.md の BR8）。選んだ形式のファイルと、形式によらず result/reconciliation.json を書く。 */
public interface ReportWriter {

    /**
     * 実行ディレクトリにレポートを書く。
     *
     * @param model レポートの入力
     * @param formats 形式（jsonl・json・csv・md の1つ以上）
     * @param language 言語
     * @param runDirectory 実行ディレクトリ
     * @return 書いたファイル
     */
    List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory);

    /**
     * 既定の実装（全形式）を作る。
     *
     * @param messages 文言
     * @return 出力の部品
     */
    static ReportWriter create(Messages messages) {
        return new CompositeReportWriter(messages);
    }
}
