package com.ndonozo.servicioturnosreservas.reservation.application.usecases;

import com.ndonozo.servicioturnosreservas.reservation.domain.exception.ReservationConflictException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.*;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.CancelReservationUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.AppointmentCancellationPort;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;


@Component
@RequiredArgsConstructor
public class CancelReservationUseCaseImpl implements CancelReservationUseCase {
    private final ReservationProcessRepository repository ;
    private final AppointmentCancellationPort cancellationPort;
    private final Clock clock;

    @Override
    public CancelReservationResult cancelReservation(CancelReservationCommand command){
        return repository.findByReservationProcessIdAndUserId(command.reservationProcessId(), command.userId()).map(process -> cancel(process, command))
                .orElseGet(CancelReservationResult.NotFound::new);

    // Un proceso ajeno se trata igual que uno inexistente: no revelamos que existe
    }
    private CancelReservationResult cancel(ReservationProcess process, CancelReservationCommand command){

        // Idempotente: ya cancelada( ya sea por un pedido anterior o por el evento de Kafka, no se puede llamar a la catedra

        if(process.status() == ReservationStatus.CANCELLED){
            return new CancelReservationResult.Cancelled(process);
        }
        if(process.status() !=  ReservationStatus.CONFIRMED){
            return new CancelReservationResult.InvalidState();
        }
        // Un solo intento y fuera de la transaccion de la base: Tras un timeout el usuario puede repetir y la catedra es idempotente
        return switch (cancellationPort.cancel(process.reservationProcessId(), command.reason())) {
            case CancelAppointmentResult.Cancelled cancelled -> cancelled(process);
            // La cátedra la tiene en un estado que no se cancela: nuestro CONFIRMED quedó desactualizado.
            case CancelAppointmentResult.NotCancellable notCancellable -> new CancelReservationResult.InvalidState();
        };


    }
    private CancelReservationResult cancelled(ReservationProcess process){
        try{
            return new CancelReservationResult.Cancelled(repository.save(process.transitionTo(ReservationStatus.CANCELLED, Instant.now(clock))));

        } catch (ReservationConflictException e){

            // el evento de kafka llego primero y ya lo cancelo: se devuelve que es lo que se guardo
            return repository.findByReservationProcessIdAndUserId(process.reservationProcessId(), process.userId())
                    .filter(actual -> actual.status() == ReservationStatus.CANCELLED)
                    .<CancelReservationResult>map(CancelReservationResult.Cancelled::new).orElseThrow(()-> e);
        }
    }


}


//cancelar una reserva propia confirmada
//primero se le pide una cancelacion a la catedra y recien despues se guarda el estado CANCELLED: nunca se muestra
//como cancelada una reserva que todavia esta viva en la catedra . Si ya esta cancelada no se llama  a la catedra