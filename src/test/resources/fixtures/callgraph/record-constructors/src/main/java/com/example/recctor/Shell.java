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
 * 入れ子の record を持つ record（レビューの指摘 R-02）。外側と入れ子の record は、コンストラクタの形がすべて同じ（入れ子の record の new と this(...)
 * が外側の record のコンストラクタに解決されないことを確かめる）。
 */
public record Shell(String name, int n) {

    public Shell {
        Mark.shell(name);
    }

    public Shell(String name) {
        this(name, 0);
    }

    /** record の中に入れ子になった record。 */
    public record Core(String name, int n) {

        public Core {
            Mark.core(name);
        }

        public Core(String name) {
            this(name, 0);
        }
    }
}
