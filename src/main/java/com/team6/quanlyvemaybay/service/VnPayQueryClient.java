package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
class VnPayQueryClient {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final String[] RESPONSE_FIELDS = {
            "vnp_ResponseId", "vnp_Command", "vnp_ResponseCode", "vnp_Message", "vnp_TmnCode",
            "vnp_TxnRef", "vnp_Amount", "vnp_BankCode", "vnp_PayDate", "vnp_TransactionNo",
            "vnp_TransactionType", "vnp_TransactionStatus", "vnp_OrderInfo", "vnp_PromotionCode",
            "vnp_PromotionAmount"
    };

    private final PaymentProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    VnPayQueryClient(PaymentProperties properties) {
        this.properties = properties;
    }

    enum Outcome { PAID, FAILED, NOT_FOUND, REVIEW }

    record Result(Outcome outcome, String amount, String partnerId, String reviewCode) {}

    Optional<Result> queryExpired(String reference, LocalDateTime created) throws IOException, InterruptedException {
        PaymentProperties.VnPayProperties config = properties.getVnpay();
        if (config.isSimulationEnabled() || !StringUtils.hasText(config.getHashSecret())
                || !StringUtils.hasText(config.getTmnCode()) || "DTUTEAM6".equalsIgnoreCase(config.getTmnCode())
                || !StringUtils.hasText(config.getQueryUrl())) {
            return Optional.empty();
        }

        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_RequestId", UUID.randomUUID().toString().replace("-", ""));
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "querydr");
        params.put("vnp_TmnCode", config.getTmnCode());
        params.put("vnp_TxnRef", reference);
        params.put("vnp_TransactionDate", created.format(DATE_FORMAT));
        params.put("vnp_CreateDate", LocalDateTime.now(VnPayService.VNP_ZONE).format(DATE_FORMAT));
        params.put("vnp_IpAddr", config.getQueryIp());
        params.put("vnp_OrderInfo", "Tra cuu giao dich " + reference);
        params.put("vnp_SecureHash", VnPayService.hmacSHA512(config.getHashSecret(), String.join("|", params.values())));

        HttpRequest request = HttpRequest.newBuilder(URI.create(config.getQueryUrl()))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(params)))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Không truy vấn được VNPay, HTTP " + response.statusCode());
        }
        return readVerifiedResult(mapper.readTree(response.body()), reference, config.getTmnCode(), config.getHashSecret());
    }

    static Optional<Result> readVerifiedResult(JsonNode response, String reference, String merchant, String secret)
            throws IOException {
        String data = Arrays.stream(RESPONSE_FIELDS)
                .map(field -> response.path(field).asString(""))
                .collect(Collectors.joining("|"));
        String expected = VnPayService.hmacSHA512(secret, data);
        String signature = response.path("vnp_SecureHash").asString("").toLowerCase(Locale.ROOT);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), signature.getBytes(StandardCharsets.US_ASCII))
                || !"querydr".equals(response.path("vnp_Command").asString(""))
                || !merchant.equals(response.path("vnp_TmnCode").asString(""))
                || !reference.equals(response.path("vnp_TxnRef").asString(""))) {
            throw new IOException("Phản hồi truy vấn VNPay không khớp giao dịch");
        }

        String code = response.path("vnp_ResponseCode").asString("");
        String status = response.path("vnp_TransactionStatus").asString("");
        if ("91".equals(code)) {
            return Optional.of(new Result(Outcome.NOT_FOUND, null, null, null));
        }
        if (!"00".equals(code)) {
            return Optional.empty();
        }
        String partnerId = response.path("vnp_TransactionNo").asString("");
        return switch (status) {
            case "00" -> "01".equals(response.path("vnp_TransactionType").asString(""))
                    ? Optional.of(new Result(Outcome.PAID, response.path("vnp_Amount").asString(""), partnerId, null))
                    : Optional.empty();
            case "02" -> Optional.of(new Result(Outcome.FAILED, null, partnerId, null));
            case "04", "07" -> Optional.of(new Result(Outcome.REVIEW, null, partnerId, status));
            default -> Optional.empty();
        };
    }
}
