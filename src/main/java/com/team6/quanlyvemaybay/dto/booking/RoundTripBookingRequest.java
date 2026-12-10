package com.team6.quanlyvemaybay.dto.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record RoundTripBookingRequest(
        @NotNull @Valid BookingRequest chieuDi,
        @NotNull @Positive Long hangVeChieuVeId,
        @NotNull UUID maYeuCau
) {}
