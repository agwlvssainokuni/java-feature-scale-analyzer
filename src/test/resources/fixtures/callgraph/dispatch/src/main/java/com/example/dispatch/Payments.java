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

/** PaymentService に実装2つ。default メソッドを1つの実装だけが上書きする（FR3.4）。 */
interface PaymentService {

    void pay(int amount);

    default String name() {
        return "payment";
    }
}

class CardPayment implements PaymentService {

    @Override
    public void pay(int amount) {
    }
}

class BankPayment implements PaymentService {

    @Override
    public void pay(int amount) {
    }

    @Override
    public String name() {
        return "bank";
    }
}
