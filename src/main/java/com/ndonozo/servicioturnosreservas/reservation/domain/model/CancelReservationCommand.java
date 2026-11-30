package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public record CancelReservationCommand(
        long userId,
        String reservationProcessId,
        String reason
) {
}
