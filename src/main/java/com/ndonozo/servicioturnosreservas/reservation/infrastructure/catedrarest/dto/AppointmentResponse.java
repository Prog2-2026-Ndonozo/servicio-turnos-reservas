package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

@JsonIgnoreProperties(ignoreUnknown = true)

public record AppointmentResponse(
        Long reservationId,
        String reservationProcessId,
        String externalPatientId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        Long professionalId,
        String professionalFirstName,
        String professionalLastName,
        AppointmentStatus status,
        Instant createdAt,
        Instant confirmedAt,
        Instant cancelledAt

) {
}
