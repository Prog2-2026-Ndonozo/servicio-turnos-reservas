package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;



import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** Una reserva del usuario. No incluye el teléfono ni los datos del paciente (ADR-0012). */
public record ReservationItemResponse(
        @Schema(description = "Identificador de la reserva en la cátedra. Puede faltar mientras el teléfono está pendiente",
                example = "8251")
        Long reservationId,
        @Schema(description = "Identificador del proceso de reserva", example = "process-a92b47d0")
        String reservationProcessId,
        @Schema(description = "Fecha del turno", example = "2026-11-30")
        LocalDate appointmentDate,
        @Schema(description = "Hora local de inicio", type = "string", example = "09:30")
        LocalTime startTime,
        @Schema(description = "Hora local de fin", type = "string", example = "10:00")
        LocalTime endTime,
        @Schema(description = "Profesional del turno", example = "15")
        long professionalId,
        @Schema(description = "Nombre del profesional", example = "Ana")
        String professionalFirstName,
        @Schema(description = "Apellido del profesional", example = "Gomez")
        String professionalLastName,
        @Schema(description = "Estado de la reserva en la cátedra", example = "CONFIRMED")
        AppointmentStatus status,
        @Schema(description = "Cuándo se creó la reserva (UTC)", example = "2026-11-30T14:35:00Z")
        Instant createdAt,
        @Schema(description = "Cuándo se confirmó (UTC); null si todavía no", example = "2026-11-30T14:36:00Z")
        Instant confirmedAt,
        @Schema(description = "Cuándo se canceló (UTC); null si no se canceló")
        Instant cancelledAt
) {
}