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
package cherry.fsa.suggest;

/**
 * エントリポイントの候補の種類（entities.md、BR1.6）。
 *
 * <p>宣言の順が、1つのメソッドが複数の種類に当てはまるときに選ぶ順（先のものを選ぶ）。
 */
public enum TriggerKind {
    /** Controller のリクエストマッピング付きメソッド（BR1.2）。 */
    REQUEST_MAPPING,
    /** イベントリスナーのメソッド（BR1.3）。 */
    EVENT_LISTENER,
    /** 定期実行のメソッド（BR1.3）。 */
    SCHEDULED,
    /** CommandLineRunner・ApplicationRunner の run（BR1.4）。 */
    RUNNER
}
