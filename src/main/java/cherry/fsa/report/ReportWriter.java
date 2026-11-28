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

/** 結果の出力（C5、E6）。u1 は md の「総量の整合」「機能別の規模」の2節だけ（BR9.2・BR9.3）。 */
public interface ReportWriter {

    /**
     * 実行ディレクトリにレポートを書く。
     *
     * @param model レポートの入力
     * @param formats 形式（u1 は MD だけ）
     * @param language 言語
     * @param runDirectory 実行ディレクトリ
     * @return 書いたファイル
     */
    List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory);

    /**
     * Markdown の既定の実装を作る。
     *
     * @param messages 文言
     * @return 出力の部品
     */
    static ReportWriter create(Messages messages) {
        return new MarkdownReportWriter(messages);
    }
}
