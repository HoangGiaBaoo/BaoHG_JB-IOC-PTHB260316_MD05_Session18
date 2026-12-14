package com.storex.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.Map;

/** Cac endpoint chi de demo bai tap (khong dung tren production). */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private static final Logger log = LoggerFactory.getLogger(DemoController.class);

    /** Logger rieng chi ghi vao FILE (xem logback-spring.xml) de khong lam ngap console. */
    private static final Logger floodLog = LoggerFactory.getLogger("com.storex.demo.flood");

    private static final String FILLER = "x".repeat(150);
    private static final int MAX_MB = 100;

    /** Bai 3: ghi log.error("Lỗi DB") -> kenh Discord nhan thong bao mau do. */
    @GetMapping("/db-error")
    public ProblemDetail dbError() {
        log.error("Lỗi DB", new SQLException("Connection is not available, request timed out after 30000ms"));
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Đã ghi log ERROR 'Lỗi DB' - kiểm tra kênh Discord");
    }

    /**
     * Bai 4: ghi khoang {@code mb} MB log vao file de thay RollingFileAppender cat file khi vuot 10MB
     * (khong can doi sang ngay moi). Vi du: GET /api/demo/flood?mb=25 -> application-yyyy-MM-dd.0.log, .1.log ...
     */
    @GetMapping("/flood")
    public Map<String, Object> flood(@RequestParam(defaultValue = "25") int mb) {
        int safeMb = Math.max(1, Math.min(mb, MAX_MB));
        long lines = safeMb * 1024L * 1024L / 290; // ~290 byte moi dong (ca prefix requestId, thoi gian...)
        for (long i = 1; i <= lines; i++) {
            floodLog.info("flood line {} {}", i, FILLER);
        }
        log.info("Đã ghi {} dòng (~{} MB) vào logs/application.log", lines, safeMb);
        return Map.of("linesWritten", lines, "approxMb", safeMb);
    }
}
