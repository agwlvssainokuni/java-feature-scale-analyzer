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
package com.example.cycle;

/** 互いに呼び合う2つのメソッド（FR3.1）。 */
public class Cycle {

    public void start() {
        ping(3);
    }

    void ping(int n) {
        if (n > 0) {
            pong(n - 1);
        }
    }

    void pong(int n) {
        if (n > 0) {
            ping(n - 1);
        }
    }
}
