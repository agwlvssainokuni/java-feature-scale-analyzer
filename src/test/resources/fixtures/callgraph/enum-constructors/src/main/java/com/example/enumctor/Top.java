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

/** 最上位の enum（enum-ctor-cleanup FR2.2・FR2.4。これまでも正しかった形）。this(...) と this() で委ねる。 */
public enum Top {
    ALPHA("a"),
    BETA("b", 2),
    GAMMA;

    Top(String name) {
        this(name, 0);
    }

    Top(String name, int rank) {
        Mark.top(name);
    }

    Top() {
        this("default");
    }
}
