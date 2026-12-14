package com.storex.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;

/** Cac endpoint chi de demo bai tap (khong dung tren production). */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private static final Logger log = LoggerFactory.getLogger(DemoController.class);

    /** Bai 3: ghi log.error("Lỗi DB") -> kenh Discord nhan thong bao mau do. */
    @GetMapping("/db-error")
    public ProblemDetail dbError() {
        log.error("Lỗi DB", new SQLException("Connection is not available, request timed out after 30000ms"));
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Đã ghi log ERROR 'Lỗi DB' - kiểm tra kênh Discord");
    }
}
