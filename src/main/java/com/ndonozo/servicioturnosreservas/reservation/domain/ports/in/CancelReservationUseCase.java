package com.ndonozo.servicioturnosreservas.reservation.domain.ports.in;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.CancelReservationCommand;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.CancelReservationResult;

public interface CancelReservationUseCase {
    CancelReservationResult cancelReservation(CancelReservationCommand command);
}
