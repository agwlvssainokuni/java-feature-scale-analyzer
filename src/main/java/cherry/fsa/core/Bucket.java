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
package cherry.fsa.core;

/** 機能以外の枠（C1）。 */
public enum Bucket {
    /** 基盤・共通枠（基盤コード定義の規則に当てはまった行）。 */
    PLATFORM,
    /** どの機能からも到達しない。 */
    UNREACHED,
    /** 帰属先のないコメント・空行。 */
    UNATTRIBUTED,
    /** 構文を解析できなかったファイル。 */
    UNPARSED
}
