package com.example.order;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 受注の画面からの入口。 */
@RestController
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/orders")
    public String place(String orderId) {
        orderService.validate(orderId);
        return orderService.register(orderId);
    }

    @PostMapping("/orders/cancel")
    public void cancel(String orderId) {
        // 取り消しの前に確かめる
        orderService.validate(orderId);
    }
}
