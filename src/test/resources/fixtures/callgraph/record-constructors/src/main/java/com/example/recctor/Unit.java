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

/** compact constructor と、this(...) で委ねる別の形のコンストラクタを持つ record（MethodUnit の形。record-ctor-edges FR4.2）。 */
public record Unit(String name, int size, boolean flag) {

    public Unit {
        Validate.notBlank(name);
    }

    public Unit(String name, int size) {
        this(name, size, false);
    }
}
