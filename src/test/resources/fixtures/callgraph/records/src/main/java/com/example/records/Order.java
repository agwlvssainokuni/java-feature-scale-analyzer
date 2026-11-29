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
package com.example.records;

import java.util.ArrayList;
import java.util.List;

/** 明細を持つ注文。入れ子の型の中から、record の読み出しを引数にしてソースのメソッドを呼ぶ。 */
public class Order {

    private final List<Line> lines = new ArrayList<>();

    public void add(Line line) {
        lines.add(line);
    }

    public List<Line> lines() {
        return lines;
    }

    /** 入れ子の型。 */
    public static final class Summary {

        public String describe(Line line) {
            return Checks.label(line.id()) + " x" + line.quantity();
        }
    }
}
