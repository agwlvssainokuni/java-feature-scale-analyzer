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
package com.example.order;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** 受注の業務の処理。 */
public class OrderService {

    private final List<OrderLine> lines = new ArrayList<>();

    /** 2つの機能が共有する入力の確認。 */
    public void validate(Object input) {
        var value = Objects.requireNonNull(input, "input");
        String kind = switch (value) {
            case String s when s.isBlank() -> "blank";
            case String s -> "text";
            default -> "other";
        };
        if (kind.equals("blank")) {
            throw new IllegalArgumentException("空の入力です");
        }
    }

    public String register(String orderId) {
        lines.add(new OrderLine(orderId, 1));
        return orderId;
    }

    public String legacyExport() {
        return "legacy";
    }
}
// ファイルの末尾のコメント
