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
package com.example.recctor;

import java.util.List;

/** compact constructor からだけ呼ばれる確かめ（compact constructor に辺がなければ、ここにも届かない）。 */
public final class Validate {

    private Validate() {}

    public static void nonNegative(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("negative");
        }
    }

    public static void notBlank(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("blank");
        }
    }

    public static void notEmpty(List<String> values) {
        if (values.isEmpty()) {
            throw new IllegalArgumentException("empty");
        }
    }

    public static void notBlankInner(String value) {
        if (value.isBlank()) {
            throw new IllegalArgumentException("blank");
        }
    }
}
