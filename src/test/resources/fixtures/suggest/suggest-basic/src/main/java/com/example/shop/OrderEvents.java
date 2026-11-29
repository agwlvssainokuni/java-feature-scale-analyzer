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
package com.example.shop;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 受注のイベントと定期実行。 */
@Component
public class OrderEvents {

    private final OrderService orderService;

    public OrderEvents(OrderService orderService) {
        this.orderService = orderService;
    }

    @EventListener
    public void onPlaced(OrderForm form) {
        orderService.place(form);
    }

    @Scheduled(cron = "0 0 1 * * *")
    public void nightlyPurge() {
        orderService.purge();
    }
}
