package com.ndonozo.servicioturnosreservas.reservation.domain.ports.in;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ListReservationQuery;

// solo devuelve reservas del usuario. Si la catedra no responde, falla con una excepcion de integracion
public interface ListMyReservationsUseCase {
    AppointmentPage listMyReservations(ListReservationQuery query);
}
