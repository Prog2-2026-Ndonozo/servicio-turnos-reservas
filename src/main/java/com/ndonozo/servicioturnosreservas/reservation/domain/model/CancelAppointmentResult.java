package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public sealed interface CancelAppointmentResult {
    record Cancelled() implements CancelAppointmentResult{}
    record NotCancellable() implements CancelAppointmentResult{}
}
