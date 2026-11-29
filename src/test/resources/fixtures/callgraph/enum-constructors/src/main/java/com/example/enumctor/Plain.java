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
 * 明示した引数のないコンストラクタを持つクラスの中の enum（enum-ctor-cleanup FR2.4）。enum の引数のあるコンストラクタから、引数のない形へ this() で委ねる。
 */
public class Plain {

    public Plain() {
        Mark.plain("plain");
    }

    /** クラスの中に入れ子になった enum。 */
    public enum Mode {
        ON("on");

        Mode(String name) {
            this();
            Mark.mode(name);
        }

        Mode() {
            Mark.mode("default");
        }
    }
}
