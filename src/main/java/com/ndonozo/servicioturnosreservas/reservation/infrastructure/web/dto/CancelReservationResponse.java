package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record CancelReservationResponse(
        @Schema(description = "Identificador del proceso de reserva", example = "process-a92b47d0")
        String reservationProcessId,
        @Schema(description = "Identificador de la reserva en la cátedra", example = "8251")
        Long reservationId,
        @Schema(description = "Estado local del proceso", example = "CANCELLED")
        String status
) {
}