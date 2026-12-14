package com.storex.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Bai 2: gan 1 requestId (UUID) cho moi request va dua vao MDC cua Logback.
 * Moi dong log trong cung 1 request se in ra cung requestId nho pattern %X{requestId}
 * trong logback-spring.xml.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE) // chay dau tien de moi log phia sau deu co requestId
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String MDC_KEY = "requestId";
    public static final String HEADER = "X-Request-Id";

    /** Chi nhan requestId tu client/gateway neu dung dinh dang, tranh log injection (CRLF...). */
    private static final Pattern VALID_ID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = resolveRequestId(request);

        MDC.put(MDC_KEY, requestId);         // FIX: dua requestId vao MDC context cua Logback
        response.setHeader(HEADER, requestId); // tra ve cho client de doi chieu khi bao loi
        try {
            filterChain.doFilter(request, response);
        } finally {
            // Thread cua Tomcat duoc tai su dung: phai xoa, neu khong request sau se mang requestId cu
            MDC.remove(MDC_KEY);
        }
    }

    private String resolveRequestId(HttpServletRequest request) {
        String incoming = request.getHeader(HEADER);
        if (incoming != null && VALID_ID.matcher(incoming).matches()) {
            return incoming; // giu nguyen id tu API Gateway / service goi truoc de trace xuyen service
        }
        return UUID.randomUUID().toString();
    }
}
