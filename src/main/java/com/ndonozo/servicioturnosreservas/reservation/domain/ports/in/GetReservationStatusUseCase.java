package com.ndonozo.servicioturnosreservas.reservation.domain.ports.in;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusResult;

public interface GetReservationStatusUseCase {
    ReservationStatusResult getReservationStatus(ReservationStatusQuery query);
}
