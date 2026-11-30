package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public record ListReservationQuery(
        long userId,
        AppointmentStatus status,
        int page,
        int size
) {
}
