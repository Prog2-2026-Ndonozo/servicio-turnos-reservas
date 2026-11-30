package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.mapper;



import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentListResponse;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentResponse;
import org.springframework.stereotype.Component;

@Component
public class CatedraAppointmentMapper {

    public AppointmentPage toDomain(AppointmentListResponse response, int page, int size) {
        return new AppointmentPage(response.appointments().stream().map(this::toDomain).toList(), page, size,
                response.totalCount());
    }

    private Appointment toDomain(AppointmentResponse dto) {
        // Sin estas claves no se puede asociar la reserva a un usuario ni mostrarla: la respuesta no cumple el contrato.
        if (dto.reservationProcessId() == null || dto.externalPatientId() == null || dto.status() == null
                || dto.professionalId() == null) {
            throw new CatedraIntegrationException("La cátedra devolvió una reserva incompleta");
        }
        return new Appointment(dto.reservationId(), dto.reservationProcessId(), dto.externalPatientId(),
                dto.appointmentDate(), dto.startTime(), dto.endTime(), dto.professionalId(), dto.professionalFirstName(),
                dto.professionalLastName(), dto.status(), dto.createdAt(), dto.confirmedAt(), dto.cancelledAt());
    }
}