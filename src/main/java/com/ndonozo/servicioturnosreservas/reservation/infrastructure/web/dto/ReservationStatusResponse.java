package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record ReservationStatusResponse(
        @Schema(description = "Identificador del proceso de reserva", example = "process-a92b47d0")
        String reservationProcessId,
        @Schema(description = "Estado local del proceso", example = "WAITING_FOR_PHONE")
        String status,
        @Schema(description = "Momento en que vence el turno retenido (UTC). Si ya pasó y el estado sigue abierto, el barrido "
                + "lo cerrará como EXPIRED en pocos minutos", example = "2026-11-30T14:44:50Z")
        Instant expiresAt,
        @Schema(description = "Código con el que la cátedra rechazó el teléfono. Solo viene con el estado WAITING_FOR_PHONE tras un "
                + "rechazo: la app debe pedir otro teléfono. En otro caso es null", example = "INVALID_PHONE_NUMBER", nullable = true)
        String rejectionReason,
        @Schema(description = "Identificador de la reserva en la cátedra. Solo viene cuando ya está confirmada (o cancelada)",
                example = "8251", nullable = true)
        Long reservationId
) {
}