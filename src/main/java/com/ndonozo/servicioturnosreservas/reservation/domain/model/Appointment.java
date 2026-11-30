package com.ndonozo.servicioturnosreservas.reservation.domain.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

public record Appointment(
        Long reservationId,
        String reservationProcessId,
        String externalPatientId,
        LocalDate appointmentDate,
        LocalTime startTime,
        LocalTime endTime,
        long professionalId,
        String professionalFirstName,
        String professionalLastName,
        AppointmentStatus status,
        Instant createdAt,
        Instant confirmedAt,
        Instant cancelledAt


) {
}
