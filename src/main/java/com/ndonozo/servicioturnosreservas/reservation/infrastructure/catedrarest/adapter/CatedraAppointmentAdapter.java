package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.adapter;



import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.AppointmentQueryPort;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.client.CatedraAppointmentRestClient;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.mapper.CatedraAppointmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CatedraAppointmentAdapter implements AppointmentQueryPort {

    private final CatedraAppointmentRestClient client;
    private final CatedraAppointmentMapper mapper;

    @Override
    public AppointmentPage findByPatient(String externalPatientId, AppointmentStatus status, int page, int size) {
        return mapper.toDomain(client.list(externalPatientId, status, page, size), page, size);
    }
}