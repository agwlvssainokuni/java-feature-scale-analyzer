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
package com.example.core;

/** 受注のサービス。validate は2つの機能が共有する。 */
public class OrderService {

    public void validate(String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            throw new IllegalArgumentException("orderId");
        }
    }

    public String register(String orderId) {
        String normalized = TextUtil.trim(orderId);

        return "registered:" + normalized;
    }

    public String legacyExport() {
        // どの機能からも呼ばれない
        return "legacy";
    }
}
// ファイルの末尾のコメント（未帰属）
