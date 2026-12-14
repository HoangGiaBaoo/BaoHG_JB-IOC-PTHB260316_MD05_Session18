package com.storex.payment;

public class PaymentException extends RuntimeException {

    public PaymentException(String message) {
        super(message);
    }
}
