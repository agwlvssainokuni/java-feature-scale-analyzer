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
