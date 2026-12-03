package com.ndonozo.servicioturnosreservas.reservation.application.usecases;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ExternalPatientId;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ListReservationQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.ListMyReservationsUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.AppointmentQueryPort;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor

public class ListMyReservationsUseCaseImpl  implements ListMyReservationsUseCase {

    private final AppointmentQueryPort appointments;
    private final ReservationProcessRepository repository;

    @Override
    public AppointmentPage listMyReservations(ListReservationQuery query){
        String patient = ExternalPatientId.of(query.userId());
        AppointmentPage page = appointments.findByPatient(patient, query.status(), query.page(), query.size());
        if(page.items().isEmpty()){
            return page;
        }
        // el id de usuario se reutiliza si se recrea la base: la catedra puede conservar reservas de otro "user-<id>" anterior
        // La propiedad tambien la decide esta base: solo quedan los proceso que existen aca para este usuario

        Set<String> owned = repository.findOwnedProcessIds(query.userId(),
                page.items().stream().map(Appointment::reservationProcessId).toList());
        List<Appointment> mine = page.items().stream()
                .filter(appointment -> patient.equals(appointment.externalPatientId()))
                .filter(appointment -> owned.contains(appointment.reservationProcessId()))
                .toList();
        if (mine.size() < page.items().size()) {
            log.warn("Se descartaron {} de {} reservas que la cátedra devolvió para el usuario {} y no son suyas según la base",
                    page.items().size() - mine.size(), page.items().size(), query.userId());
        }
        return new AppointmentPage(mine, page.page(), page.size(), page.totalElements());
    }




}
