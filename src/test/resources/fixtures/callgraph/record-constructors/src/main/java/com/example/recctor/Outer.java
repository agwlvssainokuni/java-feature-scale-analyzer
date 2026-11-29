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
 * 入れ子の record を持つクラス（record-ctor-edges FR3.1）。外側のクラスにも、入れ子の record の正準の形と同じ引数のコンストラクタがある（入れ子の record の
 * this(...) が外側のクラスのコンストラクタに解決されないことを確かめる）。
 */
public class Outer {

    private final String name;
    private final int n;

    public Outer(String name, int n) {
        this.name = name;
        this.n = n;
    }

    public String describe() {
        return name + n;
    }

    /** 入れ子の record。 */
    public record Inner(String name, int n) {

        public Inner {
            Validate.notBlankInner(name);
        }

        public Inner(String name) {
            this(name, 0);
        }
    }
}
