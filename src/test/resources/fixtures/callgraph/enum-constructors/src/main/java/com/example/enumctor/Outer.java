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
package com.example.enumctor;

/**
 * 入れ子の enum を持つクラス（enum-ctor-cleanup FR2.1）。外側のクラスにも、enum の this(...) と同じ引数の形のコンストラクタがある（enum の this(...)
 * が外側のクラスのコンストラクタに解決されないことを確かめる）。
 */
public class Outer {

    public Outer(String name) {
        Mark.outer(name);
    }

    public Outer(String name, int rank) {
        Mark.outer(name);
    }

    /** クラスの中に入れ子になった enum。 */
    public enum Color {
        RED("r"),
        GREEN("g", 1);

        Color(String name) {
            this(name, 0);
        }

        Color(String name, int rank) {
            Mark.color(name);
        }
    }
}
