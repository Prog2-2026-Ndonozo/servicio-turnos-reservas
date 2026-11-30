package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

/** El cuerpo entero es opcional, igual que el motivo. */
public record CancelReservationRequest(
        @Schema(description = "Motivo de la cancelación (opcional, hasta 500 caracteres)", example = "No puedo asistir")
        @Size(max = 500) String reason
) {
}