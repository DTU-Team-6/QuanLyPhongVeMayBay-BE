package com.team6.quanlyvemaybay.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.math.BigDecimal;

@Configuration
@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    private VnPayProperties vnpay = new VnPayProperties();
    private PayPalProperties paypal = new PayPalProperties();

    public VnPayProperties getVnpay() {
        return vnpay;
    }

    public void setVnpay(VnPayProperties vnpay) {
        this.vnpay = vnpay;
    }

    public PayPalProperties getPaypal() {
        return paypal;
    }

    public void setPaypal(PayPalProperties paypal) {
        this.paypal = paypal;
    }

    public static class VnPayProperties {
        private String tmnCode = "";
        private String hashSecret = "";
        private String payUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
        private String queryUrl = "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction";
        private String queryIp = "127.0.0.1";
        private String returnUrl = "http://localhost:8080/api/v1/thanh-toan/vnpay/callback";
        // Chỉ bật ở máy dev/demo: không qua VNPay thật và coi giao dịch là thành công.
        private boolean simulationEnabled = false;

        public String getTmnCode() {
            return tmnCode;
        }

        public void setTmnCode(String tmnCode) {
            this.tmnCode = tmnCode;
        }

        public String getHashSecret() {
            return hashSecret;
        }

        public void setHashSecret(String hashSecret) {
            this.hashSecret = hashSecret;
        }

        public String getPayUrl() {
            return payUrl;
        }

        public void setPayUrl(String payUrl) {
            this.payUrl = payUrl;
        }

        public String getQueryUrl() {
            return queryUrl;
        }

        public void setQueryUrl(String queryUrl) {
            this.queryUrl = queryUrl;
        }

        public String getQueryIp() {
            return queryIp;
        }

        public void setQueryIp(String queryIp) {
            this.queryIp = queryIp;
        }

        public String getReturnUrl() {
            return returnUrl;
        }

        public void setReturnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
        }

        public boolean isSimulationEnabled() {
            return simulationEnabled;
        }

        public void setSimulationEnabled(boolean simulationEnabled) {
            this.simulationEnabled = simulationEnabled;
        }
    }

    public static class PayPalProperties {
        private String clientId = "";
        private String clientSecret = "";
        private String mode = "sandbox";
        private String baseUrl = "https://api-m.sandbox.paypal.com";
        private BigDecimal exchangeRateUsd = new BigDecimal("25400");
        private String returnUrl = "http://localhost:8080/api/v1/thanh-toan/paypal/capture";
        private String cancelUrl = "http://localhost:5173/thanh-toan/that-bai";
        // Chỉ bật ở máy dev/demo: không gọi PayPal và coi giao dịch là thành công.
        private boolean simulationEnabled = false;

        public String getClientId() {
            return clientId;
        }

        public void setClientId(String clientId) {
            this.clientId = clientId;
        }

        public String getClientSecret() {
            return clientSecret;
        }

        public void setClientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
        }

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public BigDecimal getExchangeRateUsd() {
            return exchangeRateUsd;
        }

        public void setExchangeRateUsd(BigDecimal exchangeRateUsd) {
            this.exchangeRateUsd = exchangeRateUsd;
        }

        public String getReturnUrl() {
            return returnUrl;
        }

        public void setReturnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
        }

        public String getCancelUrl() {
            return cancelUrl;
        }

        public void setCancelUrl(String cancelUrl) {
            this.cancelUrl = cancelUrl;
        }

        public boolean isSimulationEnabled() {
            return simulationEnabled;
        }

        public void setSimulationEnabled(boolean simulationEnabled) {
            this.simulationEnabled = simulationEnabled;
        }
    }
}
