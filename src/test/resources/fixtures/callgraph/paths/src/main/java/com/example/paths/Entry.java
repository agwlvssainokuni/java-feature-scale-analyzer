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
package com.example.paths;

/** E → A → C と E → B → C、static の初期化から呼ぶメソッド、暗黙の紐づけの getter（FR3.9・FR3.10）。 */
public class Entry {

    public void e() {
        B.b();
        A.a();
        X.m();
        new Holder().use();
    }
}

class A {

    static void a() {
        C.c();
    }
}

class B {

    static void b() {
        C.c();
    }
}

class C {

    static void c() {
    }
}

class X {

    static final int VALUE = Y.n();

    static void m() {
    }
}

class Y {

    static int n() {
        return 1;
    }
}

class Holder {

    private int value;

    void use() {
    }

    public int getValue() {
        return value;
    }
}
