package com.team6.quanlyvemaybay.dto.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record RoundTripBookingRequest(
        @NotNull @Valid BookingRequest chieuDi,
        @NotNull @Positive Long hangVeChieuVeId
) {}
