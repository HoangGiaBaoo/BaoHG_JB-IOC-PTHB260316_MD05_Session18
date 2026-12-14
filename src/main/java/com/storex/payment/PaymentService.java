package com.storex.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** Han muc 1 giao dich: vuot qua thi giao dich that bai (de demo log 'Transaction Failed'). */
    private static final BigDecimal TRANSACTION_LIMIT = new BigDecimal("10000000");

    public CheckoutResponse checkout(CheckoutRequest request) {
        log.info("Nhận yêu cầu thanh toán: userId={}, orderId={}, amount={}",
                request.userId(), request.orderId(), request.amount());

        // Cac dong DEBUG chi xuat hien khi bat level DEBUG cho package com.storex.payment (Bai 1)
        log.debug("Validate dữ liệu đơn hàng orderId={}", request.orderId());
        if (request.amount() == null || request.amount().signum() <= 0) {
            log.warn("Số tiền không hợp lệ: orderId={}, amount={}", request.orderId(), request.amount());
            throw new PaymentException("Số tiền thanh toán không hợp lệ");
        }

        log.debug("Kiểm tra hạn mức: amount={}, limit={}", request.amount(), TRANSACTION_LIMIT);
        if (request.amount().compareTo(TRANSACTION_LIMIT) > 0) {
            log.error("Transaction Failed: orderId={} vượt hạn mức {} VND", request.orderId(), TRANSACTION_LIMIT);
            throw new PaymentException("Giao dịch vượt hạn mức");
        }

        log.debug("Gọi payment gateway cho orderId={}", request.orderId());
        String transactionId = "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.debug("Payment gateway phản hồi OK, transactionId={}", transactionId);

        log.info("Transaction Success: orderId={}, transactionId={}", request.orderId(), transactionId);
        return new CheckoutResponse(request.orderId(), "SUCCESS", transactionId);
    }
}
