package com.ndonozo.servicioturnosreservas.reservation.application.usecases;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusResult;

import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.GetReservationStatusUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;


//Estado local de un proceso propio. Solo leemos la base local, sin llamar a la catedra. la catedra solo devuelve procesos
//confirmados, la idea es que el usuario visualice el estado de su reserva aunque no este confirmada

@Component
@RequiredArgsConstructor
public class GetReservationStatusUseCaseImpl implements GetReservationStatusUseCase {

    private final ReservationProcessRepository repository;


    @Override
    public ReservationStatusResult getReservationStatus(ReservationStatusQuery query){
        return repository.findByReservationProcessIdAndUserId(query.reservationProcessId(),query.userId())
                .<ReservationStatusResult>map(ReservationStatusResult.Found::new).orElseGet(ReservationStatusResult.NotFound::new);
    }
}
