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
 * クラスの中の record の中の enum（enum-ctor-cleanup FR2.1）。外側のクラスに、enum の this(...) と同じ引数の形のコンストラクタがある。
 */
public class Holder {

    public Holder(String name, int rank) {
        Mark.holder(name);
    }

    /** クラスの中に入れ子になった record。 */
    public record Slot(int index) {

        /** record の中に入れ子になった enum。 */
        public enum Level {
            LOW("l");

            Level(String name) {
                this(name, 0);
            }

            Level(String name, int rank) {
                Mark.level(name);
            }
        }
    }
}
