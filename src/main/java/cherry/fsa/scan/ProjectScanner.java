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
package cherry.fsa.scan;

/** 対象ファイルの列挙（C4。u4 でモジュールの検出と選択・除外の glob・テストコードの場所を仕上げた）。 */
public interface ProjectScanner {

    /**
     * 対象ルートの下のモジュールを検出し、.java ファイルを列挙する。
     *
     * @param request 列挙の指定
     * @return モジュールとファイルの一覧
     * @throws cherry.fsa.core.FsaInputException 対象ルートがない・ディレクトリでない、pom.xml が壊れている、検出されていないモジュールの名前を指した、除外の
     *     glob の書き方が誤っているとき
     */
    ScanResult scan(ScanRequest request);

    /**
     * 既定の実装を作る。
     *
     * @return 列挙の部品
     */
    static ProjectScanner create() {
        return new DefaultProjectScanner();
    }
}
