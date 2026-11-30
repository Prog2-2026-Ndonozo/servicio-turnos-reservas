package com.ndonozo.servicioturnosreservas.reservation.domain.ports.out;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;

public interface AppointmentQueryPort {
    AppointmentPage findByPatient(String externalPatientId, AppointmentStatus status, int page, int size);
}

// resrvas de la catedra de un paciente, si la caetdra no responde o responde con algo que no cumple el contrato