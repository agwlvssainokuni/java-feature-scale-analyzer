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
package com.example.records;

import java.util.Objects;

/** 注文の明細（record）。compact constructor の中で成分を参照し、record の中から自分の読み出しを呼ぶ（symbol-resolver-fix FR2.1）。 */
public record Line(String id, int quantity) {

    public Line {
        Objects.requireNonNull(id, "id");
        Checks.positive(quantity);
    }

    public String label() {
        return Checks.label(id());
    }
}
