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
 * 本体を持つ enum の定数（{@code SQUARE("s") { ... }}）を持つ、クラスの中の enum（enum-ctor-cleanup FR2.4）。外側のクラスにも同じ引数の形のコンストラクタがある。
 */
public class Shapes {

    public Shapes(String name, int sides) {
        Mark.shapes(name);
    }

    /** 定数が本体を持つ enum。 */
    public enum Shape {
        SQUARE("s") {
            @Override
            int sides() {
                return 4;
            }
        },
        TRIANGLE("t", 3) {
            @Override
            int sides() {
                return 3;
            }
        };

        Shape(String name) {
            this(name, 0);
        }

        Shape(String name, int sides) {
            Mark.shape(name);
        }

        abstract int sides();
    }
}
