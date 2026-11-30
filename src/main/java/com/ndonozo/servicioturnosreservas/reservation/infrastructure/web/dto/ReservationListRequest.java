package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Parámetros de GET /api/reservations. Todos son opcionales: sin ellos se listan todas, página 0 y 20 por página. */
public record ReservationListRequest(
        @Schema(description = "Solo las reservas en este estado de la cátedra", example = "CONFIRMED")
        AppointmentStatus status,
        @Schema(description = "Página, desde 0", example = "0", defaultValue = "0")
        @Min(0) Integer page,
        @Schema(description = "Reservas por página, de 1 a 100", example = "20", defaultValue = "20")
        @Min(1) @Max(100) Integer size
) {
    public ReservationListRequest {
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }
}