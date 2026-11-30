package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.client;

/** La cátedra respondió RESERVATION_NOT_CANCELLABLE (I §13.1): es una respuesta de negocio, no una falla. */
public class CatedraAppointmentNotCancellableException extends RuntimeException {

    public CatedraAppointmentNotCancellableException() {
        super("La cátedra respondió RESERVATION_NOT_CANCELLABLE");
    }
}