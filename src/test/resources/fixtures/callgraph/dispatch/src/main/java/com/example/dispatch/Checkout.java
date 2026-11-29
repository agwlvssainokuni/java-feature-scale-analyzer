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
package com.example.dispatch;

/** インターフェース・親クラス経由の呼び出しの入口（FR3.4）。 */
public class Checkout {

    private PaymentService payment;

    private OrderService orders;

    private Handler<Order> handler;

    private Greeter greeter;

    public void run() {
        payment.pay(1);
        payment.name();
        orders.place();
        orders.fix();
        OrderService.util();
        orders.callSecret();
        handler.handle(new Order());
        greeter.greet();
    }
}
