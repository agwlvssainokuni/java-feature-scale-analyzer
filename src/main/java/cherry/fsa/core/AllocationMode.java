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

/** 按分方式。u1 が使うのは EQUAL_REACH だけ（BR8.1）。 */
public enum AllocationMode {
    /** 到達した機能の数で均等に分ける。 */
    EQUAL_REACH,
    /** 呼び出し回数の比で分ける（u5）。 */
    CALL_COUNT
}
