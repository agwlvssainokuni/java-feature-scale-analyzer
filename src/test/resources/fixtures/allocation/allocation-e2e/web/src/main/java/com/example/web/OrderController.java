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
package com.example.web;

import com.example.common.Clock;
import com.example.core.OrderService;
import com.example.core.TextUtil;

/** モジュール web の入口。モジュール core のサービスを呼ぶ。 */
public class OrderController {

    private final OrderService service = new OrderService();

    public String place(String orderId) {
        // 受注の前に2回確かめる
        service.validate(orderId);
        service.validate(TextUtil.trim(orderId));
        return service.register(orderId) + Clock.now();
    }

    public void cancel(String orderId) {
        service.validate(orderId);
    }
}
