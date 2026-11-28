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
 * 按分の部品の既定の実装（functional-spec.md WF5）。
 *
 * <p>TODO(Step 8): テストを先に書くため（team.md の Testing Posture）、この時点ではまだ実装していない。Step 8 で WF5 の手順どおりに実装する。
 */
final class DefaultAllocationEngine implements AllocationEngine {

    @Override
    public AllocationResult allocate(AllocationInput input) {
        throw new UnsupportedOperationException("DefaultAllocationEngine is not implemented yet (Step 8)");
    }
}
