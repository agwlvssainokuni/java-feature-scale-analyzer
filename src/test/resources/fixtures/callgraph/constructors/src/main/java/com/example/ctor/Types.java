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
package com.example.ctor;

/** new・super(...)・this(...)・書かれていない super()・既定のコンストラクタ・親が Object（Q3）。 */
class Base {

    Base() {
        init();
    }

    void init() {
    }
}

class Child extends Base {

    private final int size;

    Child() {
        this(1);
    }

    Child(int size) {
        super();
        this.size = size;
    }
}

class Leaf extends Base {

    Leaf() {
    }
}

class Plain {

    Plain() {
    }
}

class Auto extends Base {
}
