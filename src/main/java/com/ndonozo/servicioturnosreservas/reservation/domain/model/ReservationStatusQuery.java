package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public record ReservationStatusQuery(
        long userId,
        String reservationProcessId
) {
}
