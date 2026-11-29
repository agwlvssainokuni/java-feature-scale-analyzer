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
 * 入れ子の record を持つ enum（レビューの指摘 R-02）。enum にも、入れ子の record の正準の形と同じ引数のコンストラクタがある（入れ子の record の this(...)
 * が enum のコンストラクタに解決されないことを確かめる）。
 */
public enum Kind {
    A("a", 1);

    private final String label;
    private final int rank;

    Kind(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    public String label() {
        return label;
    }

    public int rank() {
        return rank;
    }

    /** enum の中に入れ子になった record。 */
    public record Entry(String name, int n) {

        public Entry {
            Mark.entry(name);
        }

        public Entry(String name) {
            this(name, 0);
        }
    }
}
