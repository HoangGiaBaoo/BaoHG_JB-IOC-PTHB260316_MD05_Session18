package com.storex;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Bai 1: doi log level cua com.storex.payment sang DEBUG qua Actuator, khong restart context.
 */
@SpringBootTest(properties = "logging.file.path=target/test-logs")
@AutoConfigureMockMvc
class DynamicLogLevelTest {

    private static final String PAYMENT_LOGGER = "com.storex.payment";
    private static final String LOGGER_URL = "/actuator/loggers/" + PAYMENT_LOGGER;

    @Autowired
    private MockMvc mockMvc;

    @AfterEach
    void resetLevel() throws Exception {
        mockMvc.perform(post(LOGGER_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"configuredLevel\": \"INFO\"}"));
    }

    @Test
    void changeLevelToDebugAtRuntime() throws Exception {
        // Ban dau: INFO (theo application.yml) -> log.debug() bi an
        mockMvc.perform(get(LOGGER_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configuredLevel").value("INFO"));
        assertThat(LoggerFactory.getLogger(PAYMENT_LOGGER + ".PaymentService").isDebugEnabled()).isFalse();

        // Gui POST giong het Postman
        mockMvc.perform(post(LOGGER_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configuredLevel\": \"DEBUG\"}"))
                .andExpect(status().isNoContent());

        // Ngay lap tuc logger (va cac logger con) chuyen sang DEBUG
        mockMvc.perform(get(LOGGER_URL))
                .andExpect(jsonPath("$.configuredLevel").value("DEBUG"))
                .andExpect(jsonPath("$.effectiveLevel").value("DEBUG"));
        assertThat(LoggerFactory.getLogger(PAYMENT_LOGGER + ".PaymentService").isDebugEnabled()).isTrue();
    }
}
