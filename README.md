# MD05 - Session 18: Logging & Monitoring (StoreX)

Project Spring Boot giải 4 bài tập về logging cho hệ thống StoreX:

| Bài | Nội dung | File chính | Commit |
|---|---|---|---|
| 1 | Đổi log level động bằng Actuator (không restart) | `application.yml` | [0e14d47](https://github.com/HoangGiaBaoo/BaoHG_JB-IOC-PTHB260316_MD05_Session18/commit/0e14d47) |
| 2 | Theo vết request với MDC (`requestId`) | `RequestIdFilter.java`, `logback-spring.xml` | [0d201af](https://github.com/HoangGiaBaoo/BaoHG_JB-IOC-PTHB260316_MD05_Session18/commit/0d201af) |
| 3 | Custom appender bắn cảnh báo ERROR lên Discord | `DiscordAppender.java`, `logback-spring.xml` | [2fdbf64](https://github.com/HoangGiaBaoo/BaoHG_JB-IOC-PTHB260316_MD05_Session18/commit/2fdbf64) |
| 4 | Log rotation (chống đầy ổ cứng) | `logback-spring.xml` | [22eea05](https://github.com/HoangGiaBaoo/BaoHG_JB-IOC-PTHB260316_MD05_Session18/commit/22eea05) |

Mỗi bài là một commit riêng, bấm vào link commit để xem đúng phần code đã sửa của bài đó.

**Công nghệ:** Java 17, Spring Boot 3.5.16 (Web, Actuator), Logback, JUnit 5.

## Cấu trúc project

```
src/main/java/com/storex
├── StorexApplication.java
├── payment/                      # nghiệp vụ thanh toán (package được bật DEBUG ở Bài 1)
│   ├── PaymentController.java    # POST /api/payments/checkout
│   └── PaymentService.java       # log debug / info / error "Transaction Failed"
├── logging/
│   ├── RequestIdFilter.java      # Bài 2
│   └── DiscordAppender.java      # Bài 3
├── demo/DemoController.java      # /api/demo/db-error (Bài 3), /api/demo/flood (Bài 4)
└── common/GlobalExceptionHandler.java
src/main/resources
├── application.yml               # Bài 1 + cấu hình webhook Bài 3
└── logback-spring.xml            # Bài 2, 3, 4
postman/StoreX-Session18.postman_collection.json   # import vào Postman để test
```

## Chạy project

```bash
# Windows
mvnw.cmd spring-boot:run
# Linux / macOS / Git Bash
./mvnw spring-boot:run

# Chạy toàn bộ test (7 test cho cả 4 bài)
./mvnw test
```

App chạy ở `http://localhost:8080`. Import file `postman/StoreX-Session18.postman_collection.json` vào Postman: các request đã được chia sẵn theo từng bài.

---

## Bài 1: Thay đổi log level không cần restart

**Lỗi:** `management.endpoints.web.exposure.include` chỉ có `health,info` nên endpoint `/actuator/loggers` không được mở.

**Sửa** (`src/main/resources/application.yml`):

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info,loggers
```

**Test bằng Postman** (khi app đang chạy):

1. `GET http://localhost:8080/actuator/loggers/com.storex.payment` trả về `{"configuredLevel":"INFO","effectiveLevel":"INFO"}`
2. `POST http://localhost:8080/actuator/loggers/com.storex.payment`
   - Header: `Content-Type: application/json`
   - Body (raw JSON): `{ "configuredLevel": "DEBUG" }`
   - Kết quả: `204 No Content`
3. Gọi `POST /api/payments/checkout`: log DEBUG xuất hiện ngay trong console.
4. Debug xong, trả lại mức cũ bằng body `{ "configuredLevel": "INFO" }`.

**Kết quả thực tế:** cùng một request checkout, trước và sau khi POST đổi level, không restart app:

```
# Trước (INFO): chỉ có 2 dòng
INFO  com.storex.payment.PaymentService : Nhận yêu cầu thanh toán: userId=user-01, orderId=ORD-1001, amount=250000
INFO  com.storex.payment.PaymentService : Transaction Success: orderId=ORD-1001, transactionId=TXN-0EFF8AC0

# Sau khi POST {"configuredLevel":"DEBUG"}: các dòng DEBUG xuất hiện
INFO  com.storex.payment.PaymentService : Nhận yêu cầu thanh toán: userId=user-01, orderId=ORD-1001, amount=250000
DEBUG com.storex.payment.PaymentService : Validate dữ liệu đơn hàng orderId=ORD-1001
DEBUG com.storex.payment.PaymentService : Kiểm tra hạn mức: amount=250000, limit=10000000
DEBUG com.storex.payment.PaymentService : Gọi payment gateway cho orderId=ORD-1001
DEBUG com.storex.payment.PaymentService : Payment gateway phản hồi OK, transactionId=TXN-C1E828CC
INFO  com.storex.payment.PaymentService : Transaction Success: orderId=ORD-1001, transactionId=TXN-C1E828CC
```

Test tự động: `DynamicLogLevelTest`.

> **Lưu ý production:** `/actuator/loggers` cho phép thay đổi cấu hình hệ thống, nên phải được bảo vệ (Spring Security, hoặc tách ra cổng nội bộ bằng `management.server.port`), không mở public ra Internet.

---

## Bài 2: Theo vết request với MDC

**Lỗi:** filter sinh UUID nhưng không đưa vào MDC, nên Logback không biết để in ra.

**Sửa** `RequestIdFilter`:

```java
String requestId = resolveRequestId(request);   // UUID mới (hoặc X-Request-Id hợp lệ từ gateway)
MDC.put("requestId", requestId);                // FIX: đưa vào MDC
response.setHeader("X-Request-Id", requestId);  // trả về cho client đối chiếu
try {
    filterChain.doFilter(request, response);
} finally {
    MDC.remove("requestId");  // bắt buộc: thread Tomcat được tái sử dụng, không xóa sẽ dính id sang request khác
}
```

Thêm vài điểm so với đề bài:
- `@Order(HIGHEST_PRECEDENCE)`: filter chạy đầu tiên, nên mọi log phía sau đều có `requestId`.
- Header `X-Request-Id` trả về cho client: khi khách báo lỗi, chỉ cần lấy id này search trên Kibana.
- Nếu request đi qua API Gateway đã có `X-Request-Id` thì dùng lại id đó để trace xuyên service. Id phải khớp regex `[A-Za-z0-9-]{8,64}`, nếu không sẽ bị bỏ để chống log injection (chèn `\r\n` giả dòng log).

**Cấu hình** `logback-spring.xml`: in `%X{requestId}` ở **đầu** mỗi dòng (log ngoài request như lúc startup hiển thị `SYSTEM`):

```xml
<property name="FILE_PATTERN"
          value="[%-36X{requestId:-SYSTEM}] %d{yyyy-MM-dd HH:mm:ss.SSS} %5p [%t] %logger{36} : %m%n%wEx"/>
```

**Kết quả thực tế:** 2 request checkout gửi **đồng thời**, log bị xen kẽ nhưng vẫn tách được theo UUID. Dòng `Transaction Failed` có id `03537d21...`; lọc theo id này sẽ thấy ngay nó thuộc về `user-02`:

```
[03537d21-761d-43f6-8b2e-385566d0d85b] 10:47:00.807  INFO PaymentService : Nhận yêu cầu thanh toán: userId=user-02, orderId=ORD-1002, amount=99000000
[cd2b54c5-f15f-49fc-9f26-717441e67400] 10:47:00.807  INFO PaymentService : Nhận yêu cầu thanh toán: userId=user-01, orderId=ORD-1001, amount=250000
[03537d21-761d-43f6-8b2e-385566d0d85b] 10:47:00.811 DEBUG PaymentService : Validate dữ liệu đơn hàng orderId=ORD-1002
[cd2b54c5-f15f-49fc-9f26-717441e67400] 10:47:00.811 DEBUG PaymentService : Validate dữ liệu đơn hàng orderId=ORD-1001
[cd2b54c5-f15f-49fc-9f26-717441e67400] 10:47:00.811 DEBUG PaymentService : Kiểm tra hạn mức: amount=250000, limit=10000000
[03537d21-761d-43f6-8b2e-385566d0d85b] 10:47:00.811 DEBUG PaymentService : Kiểm tra hạn mức: amount=99000000, limit=10000000
[cd2b54c5-f15f-49fc-9f26-717441e67400] 10:47:00.811 DEBUG PaymentService : Gọi payment gateway cho orderId=ORD-1001
[03537d21-761d-43f6-8b2e-385566d0d85b] 10:47:00.811 ERROR PaymentService : Transaction Failed: orderId=ORD-1002 vượt hạn mức 10000000 VND
[cd2b54c5-f15f-49fc-9f26-717441e67400] 10:47:00.811  INFO PaymentService : Transaction Success: orderId=ORD-1001, transactionId=TXN-004A69B5
```

Trên Kibana chỉ cần filter `message: "03537d21-761d-43f6-8b2e-385566d0d85b"` (hoặc tách thành field `requestId` bằng Logstash/ingest pipeline).

Test tự động: `RequestIdFilterTest`.

---

## Bài 3: Bắn cảnh báo ERROR lên Discord

**Code:** `src/main/java/com/storex/logging/DiscordAppender.java`

- Kế thừa `AppenderBase<ILoggingEvent>`. Khi `level == ERROR`, appender tạo JSON theo format Discord webhook (embed **màu đỏ** `color: 15158332`) rồi gửi bằng `java.net.http.HttpClient`.
- Chọn `HttpClient` của JDK thay vì `RestTemplate` vì Logback khởi tạo appender **trước** khi Spring context sẵn sàng, nên không inject bean được.
- Nội dung tin nhắn gồm: message, logger, thread, **Request ID** (lấy từ MDC của Bài 2) và 15 dòng đầu stack trace (bản đầy đủ nằm trong file log).
- Appender được bọc trong `AsyncAppender`, nên request của người dùng không bị chậm khi Discord phản hồi lâu hoặc bị sập.
- Không gọi `log.xxx()` bên trong appender (sẽ đệ quy vô hạn). Lỗi khi gửi được báo qua `addError()` và `System.err`.
- `allowed_mentions: {parse: []}` chặn việc nội dung log chứa `@everyone` làm ping cả kênh.

**Cấu hình** (`logback-spring.xml`):

```xml
<springProperty scope="context" name="DISCORD_WEBHOOK_URL" source="storex.alert.discord.webhook-url" defaultValue=""/>

<appender name="DISCORD" class="com.storex.logging.DiscordAppender">
    <webhookUrl>${DISCORD_WEBHOOK_URL}</webhookUrl>
    <applicationName>${APP_NAME}</applicationName>
</appender>

<appender name="ASYNC_DISCORD" class="ch.qos.logback.classic.AsyncAppender">
    <filter class="ch.qos.logback.classic.filter.ThresholdFilter"><level>ERROR</level></filter>
    <neverBlock>true</neverBlock>
    <appender-ref ref="DISCORD"/>
</appender>
```

### Cách chạy với Discord thật

1. Trong Discord: **Server Settings → Integrations → Webhooks → New Webhook**, chọn kênh của team Dev, bấm **Copy Webhook URL**.
2. Đặt biến môi trường `DISCORD_WEBHOOK_URL`. **Không** dán URL vào code hay commit lên GitHub, vì ai có URL đều gửi được tin vào kênh.
   ```powershell
   # PowerShell
   $env:DISCORD_WEBHOOK_URL="https://discord.com/api/webhooks/xxx/yyy"
   .\mvnw.cmd spring-boot:run
   ```
   ```bash
   # Bash
   DISCORD_WEBHOOK_URL="https://discord.com/api/webhooks/xxx/yyy" ./mvnw spring-boot:run
   ```
   IntelliJ: *Run → Edit Configurations → Environment variables*.
3. Gọi `GET http://localhost:8080/api/demo/db-error` (chạy `log.error("Lỗi DB", ex)`). Kênh Discord sẽ nhận một thông báo đỏ.

Nếu không đặt biến môi trường, app vẫn chạy bình thường và chỉ in một cảnh báo lúc khởi động:
`WARN in com.storex.logging.DiscordAppender[DISCORD] - DiscordAppender: chua cau hinh webhookUrl ...`

**Payload thực tế** đã gửi (đã kiểm chứng bằng một webhook giả lập):

```json
{
  "username": "storex alert",
  "embeds": [{
    "title": "🚨 ERROR - storex",
    "description": "**Lỗi DB**\n```\njava.sql.SQLException: Connection is not available, request timed out after 30000ms\n  at com.storex.demo.DemoController.dbError(DemoController.java:23)\n  ...\n  ... 43 dòng nữa (xem file log)\n```",
    "color": 15158332,
    "fields": [
      { "name": "Logger", "value": "com.storex.demo.DemoController", "inline": true },
      { "name": "Thread", "value": "http-nio-8080-exec-2", "inline": true },
      { "name": "Request ID", "value": "`77ac2e99-f7d1-4e5c-a5ef-697b78bfea7e`", "inline": false }
    ],
    "timestamp": "2026-12-14T03:50:11.932Z"
  }],
  "allowed_mentions": { "parse": [] }
}
```

Log INFO/WARN không được gửi. Ngoài `/api/demo/db-error`, các log ERROR khác cũng được gửi: `Transaction Failed` (checkout vượt hạn mức) và exception không lường trước do `GlobalExceptionHandler` bắt.

Test tự động: `DiscordAppenderTest` dựng một HTTP server giả lập Discord, kiểm tra payload (màu đỏ, message, stack trace, requestId) và kiểm tra log INFO/WARN không bị gửi.

---

## Bài 4: Log rotation (ổ cứng đầy)

**Lỗi:** `FileAppender` ghi mãi vào một file `application.log` và không bao giờ cắt, nên sau 3 tháng file lên tới 40GB và làm đầy disk.

**Sửa** (`logback-spring.xml`): dùng `RollingFileAppender` + `SizeAndTimeBasedRollingPolicy`:

```xml
<appender name="FILE" class="ch.qos.logback.core.rolling.RollingFileAppender">
    <file>${LOG_DIR}/application.log</file>
    <rollingPolicy class="ch.qos.logback.core.rolling.SizeAndTimeBasedRollingPolicy">
        <fileNamePattern>${LOG_DIR}/application-%d{yyyy-MM-dd}.%i.log</fileNamePattern>
        <maxFileSize>10MB</maxFileSize>      <!-- mỗi file tối đa 10MB -->
        <maxHistory>30</maxHistory>          <!-- giữ tối đa 30 ngày, cũ hơn tự xóa -->
        <totalSizeCap>3GB</totalSizeCap>     <!-- chặn trên tổng dung lượng thư mục log -->
        <cleanHistoryOnStart>true</cleanHistoryOnStart>
    </rollingPolicy>
    <encoder>
        <pattern>${FILE_PATTERN}</pattern>
        <charset>${FILE_LOG_CHARSET}</charset>
    </encoder>
</appender>
```

- `%d{yyyy-MM-dd}`: sang ngày mới thì cắt file.
- `%i`: trong cùng một ngày, file vượt 10MB thì cắt tiếp thành `.0`, `.1`, `.2`...
- `maxHistory` + `totalSizeCap`: dung lượng log luôn có giới hạn, không thể làm đầy ổ đĩa.
- Pattern gốc của đề `%c{1.}` là cú pháp của Log4j2. Trong Logback, `%logger{n}` chỉ nhận số nguyên, nên đã đổi thành `%logger{36}`.
- Nếu muốn tiết kiệm thêm dung lượng, có thể nén file cũ bằng cách đổi đuôi pattern thành `.log.gz`. Ở đây giữ `.log` cho đúng yêu cầu đề bài.

**Test nhanh, không cần đợi qua ngày:** gọi `GET http://localhost:8080/api/demo/flood?mb=25`. Endpoint này ghi khoảng 25MB log thẳng vào file (không in ra console).

**Kết quả thực tế** trong thư mục `logs/`:

```
10485763  application-2026-12-14.0.log
10486005  application-2026-12-14.1.log
 4781912  application.log            <- file đang ghi
```

Mỗi file archive đúng khoảng 10MB, tên theo dạng `application-yyyy-MM-dd.i.log` như yêu cầu.
