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
package cherry.fsa.allocation;

import cherry.fsa.core.AllocationInput;

/**
 * 按分と総量の整合（C5、BR8.1〜BR8.7）。
 *
 * <p>Spring にもほかの部品にも依存しない純粋な Java の部品（NFR8.2）。
 */
public interface AllocationEngine {

    /**
     * 按分し、総量の整合を確かめる。
     *
     * @param input 按分の入力
     * @return 按分の結果（整合が NG でも例外にせず結果として返す）
     */
    AllocationResult allocate(AllocationInput input);

    /**
     * 既定の実装を作る。
     *
     * @return 按分の部品
     */
    static AllocationEngine create() {
        return new DefaultAllocationEngine();
    }
}
