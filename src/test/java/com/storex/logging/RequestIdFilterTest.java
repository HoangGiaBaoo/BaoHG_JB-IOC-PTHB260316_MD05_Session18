package com.storex.logging;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void putsRequestIdIntoMdcDuringRequestAndClearsAfter() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/payments/checkout");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> idSeenInsideChain = new AtomicReference<>();

        filter.doFilter(request, response, (req, res) -> idSeenInsideChain.set(MDC.get(RequestIdFilter.MDC_KEY)));

        // Trong luc xu ly request: MDC co requestId dang UUID
        assertThat(idSeenInsideChain.get()).isNotNull();
        assertThat(UUID.fromString(idSeenInsideChain.get())).isNotNull();
        // Client nhan duoc cung id qua header
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(idSeenInsideChain.get());
        // Xu ly xong: MDC da duoc don sach (thread tra ve pool khong mang id cu)
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void eachRequestGetsADifferentId() throws Exception {
        AtomicReference<String> first = new AtomicReference<>();
        AtomicReference<String> second = new AtomicReference<>();

        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (req, res) -> first.set(MDC.get(RequestIdFilter.MDC_KEY)));
        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(),
                (req, res) -> second.set(MDC.get(RequestIdFilter.MDC_KEY)));

        assertThat(first.get()).isNotEqualTo(second.get());
    }

    @Test
    void reusesValidIncomingHeaderButRejectsMaliciousOne() throws Exception {
        AtomicReference<String> seen = new AtomicReference<>();

        MockHttpServletRequest fromGateway = new MockHttpServletRequest();
        fromGateway.addHeader(RequestIdFilter.HEADER, "gateway-abc-12345");
        filter.doFilter(fromGateway, new MockHttpServletResponse(), (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY)));
        assertThat(seen.get()).isEqualTo("gateway-abc-12345");

        MockHttpServletRequest injected = new MockHttpServletRequest();
        injected.addHeader(RequestIdFilter.HEADER, "abc\r\n[FAKE] ERROR admin login");
        filter.doFilter(injected, new MockHttpServletResponse(), (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY)));
        assertThat(seen.get()).doesNotContain("FAKE");
        assertThat(UUID.fromString(seen.get())).isNotNull();
    }
}
