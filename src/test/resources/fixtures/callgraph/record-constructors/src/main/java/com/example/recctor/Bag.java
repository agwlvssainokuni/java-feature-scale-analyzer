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

/** ジェネリクスの型・型変数・入れ子の型・配列・可変長引数を部品に持つ compact constructor の record（record-ctor-edges FR4.6）。 */
public record Bag<T>(List<String> names, T item, Holder.Tag tag, int[] counts, String... labels) {

    public Bag {
        Validate.notEmpty(names);
    }
}
