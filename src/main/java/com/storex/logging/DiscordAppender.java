package com.storex.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bai 3: Custom Logback appender - moi log ERROR se ban 1 tin nhan (embed mau do) vao kenh Discord.
 * <p>
 * Dung {@link HttpClient} cua JDK thay vi RestTemplate vi appender duoc Logback khoi tao
 * TRUOC khi Spring context san sang (khong inject bean duoc).
 * <p>
 * Appender nay gui dong bo (blocking), nen trong logback-spring.xml no duoc boc trong AsyncAppender
 * de request cua nguoi dung khong phai cho Discord phan hoi.
 * <p>
 * Luu y: KHONG duoc goi logger (log.error...) trong class nay, neu khong se de quy vo han.
 * Loi noi bo duoc bao qua addError()/System.err.
 */
public class DiscordAppender extends AppenderBase<ILoggingEvent> {

    static final int RED = 0xE74C3C;                 // 15158332 - thanh mau do ben trai embed
    private static final int MAX_TITLE = 256;         // gioi han cua Discord
    private static final int MAX_DESCRIPTION = 4000;  // Discord cho phep toi da 4096
    private static final int MAX_FIELD = 1000;        // Discord cho phep toi da 1024
    private static final int MAX_STACK_LINES = 15;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // --- Cau hinh tu logback-spring.xml (<webhookUrl>, <applicationName>, <timeoutSeconds>) ---
    private String webhookUrl;
    private String applicationName = "storex";
    private int timeoutSeconds = 5;

    private HttpClient httpClient;
    private boolean enabled;

    @Override
    public void start() {
        if (webhookUrl == null || webhookUrl.isBlank() || webhookUrl.contains("_IS_UNDEFINED")) {
            addWarn("DiscordAppender: chua cau hinh webhookUrl (bien moi truong DISCORD_WEBHOOK_URL) -> khong gui canh bao.");
            enabled = false;
        } else {
            httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(timeoutSeconds))
                    .build();
            enabled = true;
        }
        super.start();
    }

    @Override
    protected void append(ILoggingEvent eventObject) {
        if (!enabled) {
            return;
        }
        if (eventObject.getLevel().levelInt == Level.ERROR_INT) {
            sendToWebhook(eventObject);
        }
    }

    private void sendToWebhook(ILoggingEvent event) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(buildPayload(event), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            // Discord tra 204 No Content khi thanh cong; 429 = bi rate limit
            if (response.statusCode() >= 300) {
                reportProblem("Discord webhook tra ve HTTP " + response.statusCode() + ": " + response.body(), null);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            reportProblem("Khong gui duoc canh bao len Discord: " + e, e);
        }
    }

    /** Tao JSON theo format Discord webhook (embed). */
    String buildPayload(ILoggingEvent event) throws JsonProcessingException {
        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", truncate("🚨 ERROR - " + applicationName, MAX_TITLE));
        embed.put("description", buildDescription(event));
        embed.put("color", RED);
        embed.put("fields", buildFields(event));
        embed.put("timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", applicationName + " alert");
        payload.put("embeds", List.of(embed));
        // Noi dung log co the chua du lieu nguoi dung -> chan @everyone / @here bi chen vao
        payload.put("allowed_mentions", Map.of("parse", List.of()));

        return objectMapper.writeValueAsString(payload);
    }

    private String buildDescription(ILoggingEvent event) {
        String message = truncate(event.getFormattedMessage(), 1000);
        StringBuilder description = new StringBuilder("**").append(message).append("**");

        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable != null) {
            int room = MAX_DESCRIPTION - description.length() - 12; // chua cho ``` va xuong dong
            String stackTrace = shortStackTrace(ThrowableProxyUtil.asString(throwable)).replace("```", "'''");
            description.append("\n```\n").append(truncate(stackTrace, room)).append("\n```");
        }
        return description.toString();
    }

    /** Chi giu vai dong dau cua stack trace cho de doc tren Discord (ban day du nam trong file log). */
    private static String shortStackTrace(String stackTrace) {
        String[] lines = stackTrace.split("\\r?\\n");
        if (lines.length <= MAX_STACK_LINES) {
            return String.join("\n", lines);
        }
        return String.join("\n", Arrays.copyOf(lines, MAX_STACK_LINES))
                + "\n\t... " + (lines.length - MAX_STACK_LINES) + " dòng nữa (xem file log)";
    }

    private List<Map<String, Object>> buildFields(ILoggingEvent event) {
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field("Logger", event.getLoggerName(), true));
        fields.add(field("Thread", event.getThreadName(), true));

        // Lien ket voi Bai 2: requestId trong MDC giup tim toan bo log cua request bi loi tren Kibana
        String requestId = event.getMDCPropertyMap().get(RequestIdFilter.MDC_KEY);
        if (requestId != null) {
            fields.add(field("Request ID", "`" + requestId + "`", false));
        }
        return fields;
    }

    private static Map<String, Object> field(String name, String value, boolean inline) {
        Map<String, Object> field = new LinkedHashMap<>();
        field.put("name", name);
        field.put("value", truncate(value == null || value.isBlank() ? "-" : value, MAX_FIELD));
        field.put("inline", inline);
        return field;
    }

    private static String truncate(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, Math.max(0, max - 3)) + "...";
    }

    private void reportProblem(String message, Throwable cause) {
        addError(message, cause);
        System.err.println("[DiscordAppender] " + message); // khong dung logger de tranh de quy
    }

    // --- Setters de Logback gan gia tri tu XML ---

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl == null ? null : webhookUrl.trim();
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }
}
