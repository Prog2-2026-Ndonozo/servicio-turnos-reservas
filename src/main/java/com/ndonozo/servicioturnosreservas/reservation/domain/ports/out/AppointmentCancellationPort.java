package com.ndonozo.servicioturnosreservas.reservation.domain.ports.out;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.CancelAppointmentResult;

public interface AppointmentCancellationPort {
    CancelAppointmentResult cancel(String reservationProcessId, String reason);
}
