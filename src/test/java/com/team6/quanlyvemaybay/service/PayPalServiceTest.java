package com.team6.quanlyvemaybay.service;

import com.team6.quanlyvemaybay.config.PaymentProperties;
import com.team6.quanlyvemaybay.entity.DatCho;
import com.team6.quanlyvemaybay.entity.ThanhToan;
import com.team6.quanlyvemaybay.entity.VeMayBay;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiVe;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.repository.DatChoRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository;
import com.team6.quanlyvemaybay.repository.ThanhToanRepository.PaymentReference;
import com.team6.quanlyvemaybay.repository.VeMayBayRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PayPalServiceTest {
    private static final String ORDER_ID = "PAYPAL-SIM-TEST";
    private static final String REAL_ORDER_ID = "ORDER-TEST";
    @Mock private ThanhToanRepository payments;
    @Mock private DatChoRepository bookings;
    @Mock private VeMayBayRepository tickets;
    @Mock private GiuChoService giuChoService;
    private PayPalService service;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        properties.getPaypal().setSimulationEnabled(true);
        service = new PayPalService(properties, payments, bookings, tickets, giuChoService);
        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("10").claim("role", "ADMIN").build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void taoOrderBaoToanKyTuTrongUrlVaBaoGia() throws IOException {
        var request = new AtomicReference<JsonNode>();
        var mapper = new ObjectMapper();
        HttpServer provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/oauth2/token", exchange -> respond(exchange, "{\"access_token\":\"test\"}"));
        provider.createContext("/v2/checkout/orders", exchange -> {
            request.set(mapper.readTree(exchange.getRequestBody()));
            respond(exchange, """
                    {"id":"ORDER-TEST","links":[{"rel":"approve","href":"https://example.test/approve"}]}
                    """);
        });
        provider.start();
        try {
            PaymentProperties properties = new PaymentProperties();
            properties.getPaypal().setBaseUrl("http://127.0.0.1:" + provider.getAddress().getPort());
            properties.getPaypal().setClientId("test");
            properties.getPaypal().setClientSecret("test");
            var checkout = new PayPalService(properties, payments, bookings, tickets, giuChoService);
            var booking = new DatCho();
            booking.setId(3L);
            booking.setTongGiaBan(new BigDecimal("200000"));
            String returnUrl = "https://example.test/return?label=\"Vé đi\"&source=app";
            String cancelUrl = "https://example.test/cancel?source=app";

            var result = checkout.createOrder(booking, returnUrl, cancelUrl);

            assertThat(request.get().at("/application_context/return_url").asString()).isEqualTo(returnUrl);
            assertThat(request.get().at("/application_context/cancel_url").asString()).isEqualTo(cancelUrl);
            assertThat(request.get().at("/purchase_units/0/amount/value").asString()).isEqualTo("7.87");
            assertThat(request.get().at("/purchase_units/0/reference_id").asString()).isEqualTo(result.maGiaoDich());
        } finally {
            provider.stop(0);
        }
    }

    @Test
    void xacNhanPayPalChiCapNhatVeConHieuLuc() {
        DatCho booking = stubCheckout("200000", "200000");
        VeMayBay active = new VeMayBay();
        active.setTongGia(booking.getTongGiaBan());
        VeMayBay cancelled = new VeMayBay();
        cancelled.setTrangThai(TrangThaiVe.DA_HUY);
        when(tickets.findAllForUpdate(booking.getId())).thenReturn(List.of(active, cancelled));

        assertThat(service.captureOrder(ORDER_ID).trangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.DA_THANH_TOAN);
        assertThat(active.getTrangThai()).isEqualTo(TrangThaiVe.DA_THANH_TOAN);
        assertThat(cancelled.getTrangThai()).isEqualTo(TrangThaiVe.DA_HUY);
    }

    @Test
    void khongCaptureGiaoDichPayPalCuSauKhiTongTienThayDoi() {
        DatCho booking = stubCheckout("200000", "400000");

        assertThatThrownBy(() -> service.captureOrder(ORDER_ID)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("BOOKING_AMOUNT_CHANGED"));
        assertThat(booking.getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        verifyNoInteractions(tickets);
    }

    @Test
    void ghiNhanDangChoTruocKhiGoiPayPalVaChanHuy() {
        ThanhToan payment = stubCheckout(REAL_ORDER_ID, "200000", "200000");

        service.prepareCapture(REAL_ORDER_ID);

        assertThat(payment.getGhiChu()).startsWith(DoiSoatThanhToanService.PAYPAL_CAPTURE_PENDING);
        when(payments.findBlockingPayments(payment.getDatCho().getId())).thenReturn(List.of(payment));
        assertThatThrownBy(() -> new DoiSoatThanhToanService(payments, bookings)
                .kiemTraKhongCoGiaoDichDangCho(payment.getDatCho().getId()))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getCode()).isEqualTo("PAYMENT_IN_PROGRESS"));
    }

    @Test
    void doiSoatPayPalDaThuSauHuyChiDocLaiOrder() throws IOException {
        ThanhToan payment = stubCheckout(REAL_ORDER_ID, "200000", "200000");
        payment.setGhiChu(DoiSoatThanhToanService.PAYPAL_CAPTURE_PENDING);
        payment.getDatCho().setTrangThai(TrangThaiDatCho.DA_HUY);
        HttpServer provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/oauth2/token", exchange -> respond(exchange, "{\"access_token\":\"test\"}"));
        provider.createContext("/v2/checkout/orders/" + REAL_ORDER_ID, exchange -> {
            assertThat(exchange.getRequestMethod()).isEqualTo("GET");
            respond(exchange, """
                    {"status":"COMPLETED","purchase_units":[{"reference_id":"PP-TEST",
                        "payments":{"captures":[{"id":"CAPTURE-TEST","status":"COMPLETED"}]}}]}
                    """);
        });
        provider.start();
        try {
            PaymentProperties properties = new PaymentProperties();
            properties.getPaypal().setBaseUrl("http://127.0.0.1:" + provider.getAddress().getPort());
            properties.getPaypal().setClientId("test");
            properties.getPaypal().setClientSecret("test");
            PayPalService recovery = new PayPalService(properties, payments, bookings, tickets, giuChoService);

            assertThat(recovery.captureOrder(REAL_ORDER_ID).canDoiSoat()).isTrue();
            assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
            assertThat(payment.getDatCho().getTrangThai()).isEqualTo(TrangThaiDatCho.DA_HUY);
            assertThat(payment.getGhiChu()).contains("CAPTURE-TEST");
        } finally {
            provider.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"CREATED", "SAVED", "PAYER_ACTION_REQUIRED"})
    void boKhoaDonKhiPayPalXacNhanChuaCoCapture(String status) throws IOException {
        ThanhToan payment = stubCheckout(REAL_ORDER_ID, "200000", "200000");
        HttpServer provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/oauth2/token", exchange -> respond(exchange, "{\"access_token\":\"test\"}"));
        provider.createContext("/v2/checkout/orders/" + REAL_ORDER_ID, exchange -> {
            assertThat(exchange.getRequestMethod()).isEqualTo("GET");
            respond(exchange, """
                    {"status":"%s","purchase_units":[{"reference_id":"PP-TEST"}]}
                    """.formatted(status));
        });
        provider.start();
        try {
            PaymentProperties properties = new PaymentProperties();
            properties.getPaypal().setBaseUrl("http://127.0.0.1:" + provider.getAddress().getPort());
            properties.getPaypal().setClientId("test");
            properties.getPaypal().setClientSecret("test");
            PayPalService checkout = new PayPalService(properties, payments, bookings, tickets, giuChoService);

            checkout.prepareCapture(REAL_ORDER_ID);
            assertThat(DoiSoatThanhToanService.choXacNhanPayPal(payment)).isTrue();
            assertThat(checkout.captureOrder(REAL_ORDER_ID).trangThai()).isEqualTo(TrangThaiThanhToan.THAT_BAI);
            assertThat(DoiSoatThanhToanService.choXacNhanPayPal(payment)).isFalse();
            assertThat(payment.getDatCho().getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        } finally {
            provider.stop(0);
        }
    }

    @ParameterizedTest
    @CsvSource({"7.87, USD, true", "7.86, USD, false", "7.87, EUR, false"})
    void chiXuatVeKhiTienDaThuKhopBaoGiaGoc(String amount, String currency, boolean matches) throws IOException {
        ThanhToan payment = stubCheckout(REAL_ORDER_ID, "200000", "200000");
        payment.setGhiChu("Khởi tạo thanh toán PayPal (Quy đổi: 200000 VND ~ 7.87 USD)");
        VeMayBay ticket = new VeMayBay();
        when(tickets.findAllForUpdate(payment.getDatCho().getId())).thenReturn(List.of(ticket));
        HttpServer provider = mockOrder("""
                {"status":"COMPLETED","purchase_units":[{"reference_id":"PP-TEST","payments":{"captures":[{
                    "id":"CAPTURE-TEST","status":"COMPLETED","amount":{"currency_code":"%s","value":"%s"}
                }]}}]}
                """.formatted(currency, amount));
        try {
            PayPalService checkout = connectedTo(provider);
            checkout.prepareCapture(REAL_ORDER_ID);
            assertThat(payment.getGhiChu()).contains("[PAYPAL_USD=7.87]");

            assertThat(checkout.captureOrder(REAL_ORDER_ID).canDoiSoat()).isEqualTo(!matches);
            assertThat(payment.getTrangThai()).isEqualTo(TrangThaiThanhToan.THANH_CONG);
            assertThat(payment.getDatCho().getTrangThai()).isEqualTo(
                    matches ? TrangThaiDatCho.DA_THANH_TOAN : TrangThaiDatCho.CHO_THANH_TOAN);
            assertThat(ticket.getTrangThai()).isEqualTo(
                    matches ? TrangThaiVe.DA_THANH_TOAN : TrangThaiVe.CHO_THANH_TOAN);
        } finally {
            provider.stop(0);
        }
    }

    @Test
    void payPalDaDuyetNhungChuyenBayDongDuocDuaVaoDoiSoat() throws IOException {
        ThanhToan payment = stubCheckout(REAL_ORDER_ID, "200000", "200000");
        payment.setGhiChu(DoiSoatThanhToanService.PAYPAL_CAPTURE_PENDING + " [PAYPAL_USD=7.87]");
        doThrow(new BusinessException(HttpStatus.CONFLICT, "BOOKING_FLIGHT_UNAVAILABLE", "Chuyến bay đã đóng."))
                .when(giuChoService).kiemTraChuyenBayConMo(anyList());
        HttpServer provider = mockOrder("""
                {"status":"APPROVED","purchase_units":[{"reference_id":"PP-TEST",
                    "amount":{"currency_code":"USD","value":"7.87"}}]}
                """);
        try {
            var result = connectedTo(provider).captureOrder(REAL_ORDER_ID);

            assertThat(result.canDoiSoat()).isTrue();
            assertThat(result.trangThai()).isEqualTo(TrangThaiThanhToan.CHO_XU_LY);
            assertThat(result.thongBao()).doesNotContain("đã thu tiền");
            assertThat(payment.getGhiChu()).contains("Chuyến bay đã đóng");
            assertThat(payment.getDatCho().getTrangThai()).isEqualTo(TrangThaiDatCho.CHO_THANH_TOAN);
        } finally {
            provider.stop(0);
        }
    }

    private static HttpServer mockOrder(String payload) throws IOException {
        HttpServer provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/oauth2/token", exchange -> respond(exchange, "{\"access_token\":\"test\"}"));
        provider.createContext("/v2/checkout/orders/" + REAL_ORDER_ID, exchange -> {
            assertThat(exchange.getRequestMethod()).isEqualTo("GET");
            respond(exchange, payload);
        });
        provider.start();
        return provider;
    }

    private PayPalService connectedTo(HttpServer provider) {
        PaymentProperties properties = new PaymentProperties();
        properties.getPaypal().setBaseUrl("http://127.0.0.1:" + provider.getAddress().getPort());
        properties.getPaypal().setClientId("test");
        properties.getPaypal().setClientSecret("test");
        properties.getPaypal().setExchangeRateUsd(new BigDecimal("90000"));
        return new PayPalService(properties, payments, bookings, tickets, giuChoService);
    }

    private static void respond(HttpExchange exchange, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        try (var output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private DatCho stubCheckout(String bookingAmount, String paymentAmount) {
        return stubCheckout(ORDER_ID, bookingAmount, paymentAmount).getDatCho();
    }

    private ThanhToan stubCheckout(String orderId, String bookingAmount, String paymentAmount) {
        DatCho booking = new DatCho();
        booking.setId(1L);
        booking.setMaDatCho("PNRTEST");
        booking.setTongGiaBan(new BigDecimal(bookingAmount));
        ThanhToan payment = new ThanhToan("PP-TEST", booking, PhuongThucThanhToan.PAYPAL,
                new BigDecimal(paymentAmount), TrangThaiThanhToan.CHO_XU_LY);
        payment.setMaGiaoDichDoiTac(orderId);

        PaymentReference reference = mock(PaymentReference.class);
        when(reference.getDatChoId()).thenReturn(booking.getId());
        when(reference.getId()).thenReturn(2L);
        when(payments.findPayPalReferenceByMaDoiTac(orderId)).thenReturn(Optional.of(reference));
        when(bookings.findForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.findForUpdate(2L)).thenReturn(Optional.of(payment));
        return payment;
    }
}
