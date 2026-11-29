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

/**
 * compact constructor と、引数の数が同じで型の違うコンストラクタを持つ record（レビューの指摘 R-01）。引数の数だけで compact constructor
 * に結び付けると、取り違える。
 */
public record Pair(String key, int value) {

    public Pair {
        Mark.pair(key);
    }

    public Pair(int value, String key) {
        this(key, value);
    }

    public Pair(String key, long value) {
        this(key, (int) value);
    }
}
