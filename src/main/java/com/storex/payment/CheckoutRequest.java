package com.storex.payment;

import java.math.BigDecimal;

public record CheckoutRequest(String orderId, String userId, BigDecimal amount) {
}
