package com.storex.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bai 3: dung 1 HTTP server gia lap Discord webhook de kiem tra payload ma appender gui di.
 */
class DiscordAppenderTest {

    private HttpServer fakeDiscord;
    private final BlockingQueue<String> receivedBodies = new LinkedBlockingQueue<>();
    private DiscordAppender appender;
    private Logger logger;

    @BeforeEach
    void setUp() throws Exception {
        fakeDiscord = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        fakeDiscord.createContext("/api/webhooks/test", exchange -> {
            receivedBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1); // Discord tra 204 khi thanh cong
            exchange.close();
        });
        fakeDiscord.start();

        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        appender = new DiscordAppender();
        appender.setContext(context);
        appender.setApplicationName("storex-test");
        appender.setWebhookUrl("http://localhost:" + fakeDiscord.getAddress().getPort() + "/api/webhooks/test");
        appender.start();

        logger = context.getLogger("discord.appender.test");
        logger.setAdditive(false);
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        fakeDiscord.stop(0);
    }

    @Test
    void errorLogIsSentAsRedEmbed() throws Exception {
        MDC.put(RequestIdFilter.MDC_KEY, "req-123");
        try {
            logger.error("Lỗi DB", new SQLException("Connection refused"));
        } finally {
            MDC.remove(RequestIdFilter.MDC_KEY);
        }

        String body = receivedBodies.poll(5, TimeUnit.SECONDS);
        assertThat(body).isNotNull();

        JsonNode embed = new ObjectMapper().readTree(body).path("embeds").get(0);
        assertThat(embed.path("color").asInt()).isEqualTo(DiscordAppender.RED);
        assertThat(embed.path("title").asText()).contains("ERROR").contains("storex-test");
        assertThat(embed.path("description").asText())
                .contains("Lỗi DB")
                .contains("java.sql.SQLException: Connection refused");
        assertThat(embed.path("fields").toString()).contains("req-123").contains("discord.appender.test");
    }

    @Test
    void nonErrorLogsAreIgnored() throws Exception {
        logger.info("Thanh toán thành công");
        logger.warn("Sắp hết tồn kho");

        assertThat(receivedBodies.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void appenderWithoutWebhookUrlDoesNothing() {
        DiscordAppender disabled = new DiscordAppender();
        disabled.setContext(appender.getContext());
        disabled.setWebhookUrl("");
        disabled.start();

        disabled.doAppend(new ch.qos.logback.classic.spi.LoggingEvent(
                "test", logger, ch.qos.logback.classic.Level.ERROR, "Lỗi DB", null, null));

        assertThat(disabled.isStarted()).isTrue();
        assertThat(receivedBodies).isEmpty();
    }
}
