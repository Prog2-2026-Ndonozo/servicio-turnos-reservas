package com.ndonozo.servicioturnosreservas.reservation.domain.model;

//Una pagina de reservas

import java.util.List;

public record AppointmentPage(
        List<Appointment> items,
        int page,
        int size,
        long totalElements
) {
}
