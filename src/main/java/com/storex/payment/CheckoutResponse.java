package com.storex.payment;

public record CheckoutResponse(String orderId, String status, String transactionId) {
}
