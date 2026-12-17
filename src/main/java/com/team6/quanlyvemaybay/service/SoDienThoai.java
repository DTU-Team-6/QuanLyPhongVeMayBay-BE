package com.team6.quanlyvemaybay.service;

final class SoDienThoai {
    private SoDienThoai() {
    }

    static String chuanHoa(String value) {
        return value == null ? null : value.replace(" ", "").strip();
    }
}
