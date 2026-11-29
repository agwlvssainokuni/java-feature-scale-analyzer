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

import java.util.List;
import java.util.stream.Collectors;

/** record の読み出しを引数にする呼び出しと、ラムダ・メソッド参照・stream を引数にする JDK の呼び出し。 */
public class OrderService {

    private final Order order = new Order();

    public void place(Line line) {
        audit(line.id());
        order.add(line);
        new Order.Summary().describe(line);
        line.label();
    }

    public List<String> ids() {
        order.lines().forEach(l -> audit(l.id()));
        return order.lines().stream()
                .map(Line::id)
                .filter(id -> !id.isEmpty())
                .collect(Collectors.toList());
    }

    void audit(String id) {}
}
