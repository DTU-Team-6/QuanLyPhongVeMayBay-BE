package com.team6.quanlyvemaybay.controller;

import com.team6.quanlyvemaybay.dto.common.ApiResponse;
import com.team6.quanlyvemaybay.dto.common.PageResponse;
import com.team6.quanlyvemaybay.dto.payment.CloseReconciliationRequest;
import com.team6.quanlyvemaybay.dto.payment.CreatePaymentUrlRequest;
import com.team6.quanlyvemaybay.dto.payment.PaymentCallbackResponse;
import com.team6.quanlyvemaybay.dto.payment.PaymentUrlResponse;
import com.team6.quanlyvemaybay.dto.payment.TransactionHistoryDto;
import com.team6.quanlyvemaybay.entity.enums.PhuongThucThanhToan;
import com.team6.quanlyvemaybay.entity.enums.TrangThaiDatCho;
import com.team6.quanlyvemaybay.exception.BusinessException;
import com.team6.quanlyvemaybay.exception.ResourceNotFoundException;
import com.team6.quanlyvemaybay.service.DoiSoatThanhToanService;
import com.team6.quanlyvemaybay.service.PayPalService;
import com.team6.quanlyvemaybay.service.ThanhToanService;
import com.team6.quanlyvemaybay.service.VnPayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

/**
 * Controller xử lý tạo URL thanh toán và tiếp nhận callback từ cổng thanh toán (VNPay / PayPal).
 */
@RestController
@RequestMapping("/api/v1/thanh-toan")
@Tag(name = "Thanh toán", description = "Các API tạo URL thanh toán VNPay/PayPal, callback và lịch sử giao dịch")
public class ThanhToanController {
    private static final Logger LOGGER = LoggerFactory.getLogger(ThanhToanController.class);

    private final ThanhToanService thanhToanService;
    private final VnPayService vnPayService;
    private final PayPalService payPalService;
    private final DoiSoatThanhToanService doiSoatService;

    public ThanhToanController(ThanhToanService thanhToanService,
                               VnPayService vnPayService,
                               PayPalService payPalService,
                               DoiSoatThanhToanService doiSoatService) {
        this.thanhToanService = thanhToanService;
        this.vnPayService = vnPayService;
        this.payPalService = payPalService;
        this.doiSoatService = doiSoatService;
    }

    @Operation(summary = "Tạo URL thanh toán theo phương thức lựa chọn (VNPay hoặc PayPal)")
    @PostMapping("/tao-url")
    public ResponseEntity<ApiResponse<PaymentUrlResponse>> createPaymentUrl(
            @Valid @RequestBody CreatePaymentUrlRequest request,
            HttpServletRequest servletRequest) {
        String clientIp = extractClientIp(servletRequest);
        PaymentUrlResponse response = thanhToanService.createPaymentUrl(request, clientIp);
        return ResponseEntity.ok(ApiResponse.ok(response, "Khởi tạo URL thanh toán thành công"));
    }

    @Operation(summary = "Tạo URL thanh toán VNPay Sandbox")
    @PostMapping("/vnpay/create-url")
    public ResponseEntity<ApiResponse<PaymentUrlResponse>> createVnPayUrl(
            @Valid @RequestBody CreatePaymentUrlRequest request,
            HttpServletRequest servletRequest) {
        CreatePaymentUrlRequest vnpayReq = new CreatePaymentUrlRequest(
                request.datChoId(),
                PhuongThucThanhToan.VNPAY,
                request.bankCode(),
                request.returnUrl()
        );
        String clientIp = extractClientIp(servletRequest);
        PaymentUrlResponse response = thanhToanService.createPaymentUrl(vnpayReq, clientIp);
        return ResponseEntity.ok(ApiResponse.ok(response, "Khởi tạo URL thanh toán VNPay thành công"));
    }

    @Operation(summary = "Đọc kết quả VNPay khi khách trở về trang thanh toán")
    @GetMapping("/vnpay/callback")
    public ResponseEntity<ApiResponse<PaymentCallbackResponse>> handleVnPayCallback(
            @RequestParam Map<String, String> queryParams) {
        PaymentCallbackResponse response = vnPayService.handleCallback(queryParams);
        return ResponseEntity.ok(ApiResponse.ok(response, response.thongBao()));
    }

    @PostMapping("/vnpay/mo-phong/xac-nhan")
    public ApiResponse<PaymentCallbackResponse> confirmVnPaySimulation(@RequestParam Map<String, String> queryParams) {
        PaymentCallbackResponse response = vnPayService.confirmSimulation(queryParams);
        return ApiResponse.ok(response, response.thongBao());
    }

    @Operation(summary = "Nhận thông báo thanh toán trực tiếp từ máy chủ VNPay")
    @GetMapping("/vnpay/ipn")
    public Map<String, String> handleVnPayIpn(@RequestParam Map<String, String> queryParams) {
        try {
            vnPayService.handleIpn(queryParams);
        } catch (ResourceNotFoundException exception) {
            return Map.of("RspCode", "01", "Message", "Order not found");
        } catch (BusinessException exception) {
            return switch (exception.getCode()) {
                case "INVALID_CHECKSUM" -> Map.of("RspCode", "97", "Message", "Invalid signature");
                case "INVALID_AMOUNT" -> Map.of("RspCode", "04", "Message", "Invalid amount");
                case "PAYMENT_ALREADY_RECORDED" -> Map.of("RspCode", "02", "Message", "Order already confirmed");
                default -> {
                    LOGGER.warn("Không cập nhật được IPN VNPay. Lỗi nghiệp vụ {}", exception.getCode());
                    yield Map.of("RspCode", "99", "Message", "Unable to update order");
                }
            };
        } catch (RuntimeException exception) {
            LOGGER.error("Không xử lý được IPN VNPay", exception);
            return Map.of("RspCode", "99", "Message", "Unable to update order");
        }
        return Map.of("RspCode", "00", "Message", "Confirm success");
    }

    @Operation(summary = "Tạo Order thanh toán PayPal Sandbox")
    @PostMapping("/paypal/create-order")
    public ResponseEntity<ApiResponse<PaymentUrlResponse>> createPayPalOrder(
            @Valid @RequestBody CreatePaymentUrlRequest request,
            HttpServletRequest servletRequest) {
        CreatePaymentUrlRequest ppReq = new CreatePaymentUrlRequest(
                request.datChoId(),
                PhuongThucThanhToan.PAYPAL,
                null,
                request.returnUrl()
        );
        String clientIp = extractClientIp(servletRequest);
        PaymentUrlResponse response = thanhToanService.createPaymentUrl(ppReq, clientIp);
        return ResponseEntity.ok(ApiResponse.ok(response, "Khởi tạo đơn thanh toán PayPal thành công"));
    }

    @Operation(summary = "Xác nhận và capture đơn thanh toán PayPal phía Backend")
    @PostMapping("/paypal/capture")
    public ResponseEntity<ApiResponse<PaymentCallbackResponse>> capturePayPalOrder(
            @RequestParam String orderId) {
        payPalService.prepareCapture(orderId);
        PaymentCallbackResponse response = payPalService.captureOrder(orderId);
        return ResponseEntity.ok(ApiResponse.ok(response, response.thongBao()));
    }

    @Operation(summary = "Liệt kê các khoản đã thu cần phòng vé đối soát")
    @GetMapping("/can-doi-soat")
    public ApiResponse<PageResponse<PaymentCallbackResponse>> getPaymentsToReconcile(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(doiSoatService.danhSachCanDoiSoat(page, size), "Lấy danh sách giao dịch cần đối soát");
    }

    @Operation(summary = "Ghi nhận kết quả đã được xác nhận trên cổng và đóng ca đối soát")
    @PostMapping("/can-doi-soat/{maGiaoDich}/dong")
    public ApiResponse<PaymentCallbackResponse> closeReconciliation(
            @PathVariable String maGiaoDich, @Valid @RequestBody CloseReconciliationRequest request) {
        PaymentCallbackResponse result = doiSoatService.dongCa(maGiaoDich, request);
        return ApiResponse.ok(result, result.thongBao());
    }

    @Operation(summary = "Xem lịch sử giao dịch vé máy bay (hỗ trợ lọc ngày, trạng thái, phân trang)")
    @GetMapping("/lich-su")
    public ResponseEntity<ApiResponse<PageResponse<TransactionHistoryDto>>> getTransactionHistory(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tuNgay,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate denNgay,
            @RequestParam(required = false) TrangThaiDatCho trangThai,
            @RequestParam(defaultValue = "false") boolean chiConHanGiuCho,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageResponse<TransactionHistoryDto> history =
                thanhToanService.getHistory(tuNgay, denNgay, trangThai, chiConHanGiuCho, page, size);
        return ResponseEntity.ok(ApiResponse.ok(history, "Lấy lịch sử giao dịch thành công"));
    }

    @Operation(summary = "Lấy đúng đơn đặt chỗ đang chờ thanh toán theo ID")
    @GetMapping("/dat-cho/{id}")
    public ApiResponse<TransactionHistoryDto> getPendingBooking(@PathVariable Long id) {
        return ApiResponse.ok(thanhToanService.getPendingBooking(id), "Lấy đơn đặt chỗ thành công");
    }

    private String extractClientIp(HttpServletRequest request) {
        String xf = request.getHeader("X-Forwarded-For");
        if (xf != null && !xf.isBlank()) {
            return xf.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
