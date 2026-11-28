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
package cherry.fsa.linecount;

import cherry.fsa.scan.SourceFile;

/** 行の分類（C2、BR3.1・BR3.2）。 */
public interface LineClassifier {

    /**
     * ファイルの各行を CODE / COMMENT / BLANK に分類する。
     *
     * @param file 対象のファイル
     * @param content ファイルの内容（UTF-8）
     * @return 行の分類
     */
    FileLineProfile classify(SourceFile file, byte[] content);

    /**
     * 状態機械による既定の実装を作る。
     *
     * @return 行の分類の部品
     */
    static LineClassifier create() {
        return new StateMachineLineClassifier();
    }
}
