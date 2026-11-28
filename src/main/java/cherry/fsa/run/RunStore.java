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

import java.time.Clock;
import java.util.random.RandomGenerator;

/** 実行と実行ディレクトリ（C5、BR9.1）。中間データの書き出し・読み込みは u5。 */
public interface RunStore {

    /**
     * 実行 ID を作り、出力先の下に実行ディレクトリを新しく作る。既存のディレクトリは上書きしない。
     *
     * @param settings 実行の設定
     * @return 実行
     * @throws cherry.fsa.core.FsaInputException 実行ディレクトリを作れないとき
     */
    Run createRun(EffectiveSettings settings);

    /**
     * ファイルシステムの既定の実装を作る。時刻と乱数は外から受け取る（NFR7.9）。
     *
     * @param clock 時刻
     * @param random 乱数
     * @param toolVersion ツールの版
     * @return 実行の部品
     */
    static RunStore create(Clock clock, RandomGenerator random, String toolVersion) {
        return new FileSystemRunStore(clock, random, toolVersion);
    }
}
