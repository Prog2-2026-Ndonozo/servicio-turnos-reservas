package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public sealed interface  CancelReservationResult {
    record Cancelled(ReservationProcess process) implements CancelReservationResult{}
    record NotFound() implements CancelReservationResult {}
    record InvalidState() implements CancelReservationResult {}
}
