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
 * メソッドの中で宣言するローカルの record を持つクラス（レビューの指摘 R-02）。クラスにも、ローカルの record の正準の形と同じ引数のコンストラクタがある（ローカルの record
 * の new と this(...) がクラスのコンストラクタに解決されないことを確かめる）。
 */
public class Locals {

    private final String name;
    private final int n;

    public Locals(String name, int n) {
        this.name = name;
        this.n = n;
    }

    public String describe() {
        return name + n;
    }

    public static void points() {
        record Point(String name, int n) {

            Point {
                Mark.point(name);
            }

            Point(String name) {
                this(name, 0);
            }
        }
        new Point("p", 1);
        new Point("q");
    }
}
