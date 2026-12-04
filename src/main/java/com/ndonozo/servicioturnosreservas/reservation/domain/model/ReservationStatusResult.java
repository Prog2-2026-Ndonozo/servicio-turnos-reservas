package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public sealed interface ReservationStatusResult{
    record Found(ReservationProcess process) implements ReservationStatusResult{}
    record NotFound() implements  ReservationStatusResult{}
}
