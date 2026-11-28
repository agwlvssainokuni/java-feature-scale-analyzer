package com.example.order;

/** 受注の明細。 */
public record OrderLine(String orderId, int quantity) {}
