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
package com.example.implicit;

import org.springframework.stereotype.Service;

/** 呼び出し元のない DI コンストラクタと getter を持つ（FR3.8）。 */
@Service
public class OrderService {

    private final OrderRepository repository;

    private String name;

    public OrderService(OrderRepository repository) {
        this.repository = repository;
    }

    public void place() {
    }

    public String getName() {
        return name;
    }
}
