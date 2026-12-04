package com.ndonozo.servicioturnosreservas.reservation.application;

import com.ndonozo.servicioturnosreservas.reservation.application.exception.AgendaIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.AgendaUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.HoldExpiredException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.InvalidPhoneNumberException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.InvalidReservationStateException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.InvalidSlotException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.ProfessionalDisabledException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.ProfessionalNotFoundException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.ReservationNotFoundException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.SlotAlreadyHeldException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.SlotAlreadyReservedException;
import com.ndonozo.servicioturnosreservas.reservation.application.service.ReservationService;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentResultEvent;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentResultOutcome;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.CancelReservationCommand;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.CancelReservationResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ConfirmReservationCommand;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ConfirmReservationResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.CreateReservationCommand;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.CreateReservationResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.PhoneRequestResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.PhoneRequestedEvent;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationProcess;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.SubmitPhoneCommand;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.SubmitPhoneResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatusResult;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.CancelReservationUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.GetReservationStatusUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.ConfirmReservationUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.CreateReservationUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ListReservationQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.HandleAppointmentResultUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.ListMyReservationsUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.HandlePhoneRequestedUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.SubmitPhoneUseCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** La fachada traduce cada resultado del caso de uso: el proceso creado, o la excepción que la capa web convierte en HTTP. */
@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    private static final CreateReservationCommand COMANDO =
            new CreateReservationCommand(7, 15, LocalDate.of(2026, 11, 30), LocalTime.of(9, 30));

    private static final SubmitPhoneCommand ENVIAR_TELEFONO = new SubmitPhoneCommand(7, "process-1", "2615551234");

    private static final ConfirmReservationCommand CONFIRMAR =
            new ConfirmReservationCommand(7, "process-1", "Juan", "Perez");

    @Mock
    private CreateReservationUseCase useCase;

    @Mock
    private ConfirmReservationUseCase confirmUseCase;

    @Mock
    private HandlePhoneRequestedUseCase phoneUseCase;

    @Mock
    private SubmitPhoneUseCase submitPhoneUseCase;

    @Mock
    private HandleAppointmentResultUseCase resultUseCase;

    @Mock
    private ListMyReservationsUseCase listUseCase;

    @Mock
    private CancelReservationUseCase cancelUseCase;

    @Mock
    private GetReservationStatusUseCase statusUseCase;

    private ReservationService service() {
        return new ReservationService(useCase, confirmUseCase, phoneUseCase, submitPhoneUseCase, resultUseCase,
                listUseCase, cancelUseCase, statusUseCase);
    }

    @Test
    void listar_las_reservas_devuelve_la_pagina_del_caso_de_uso_sin_traducirla() {
        ListReservationQuery consulta = new ListReservationQuery(7, null, 0, 20);
        AppointmentPage pagina = new AppointmentPage(java.util.List.of(), 0, 20, 0);
        when(listUseCase.listMyReservations(consulta)).thenReturn(pagina);

        assertThat(service().listMyReservations(consulta)).isSameAs(pagina);
    }

    @Test
    void devuelve_el_proceso_creado() {
        ReservationProcess proceso = ReservationProcess.builder().reservationProcessId("process-1").build();
        when(useCase.createReservation(COMANDO)).thenReturn(new CreateReservationResult.Created(proceso));

        assertThat(service().createReservation(COMANDO)).isSameAs(proceso);
    }

    @Test
    void cada_resultado_que_no_es_exito_sale_como_su_excepcion() {
        when(useCase.createReservation(COMANDO)).thenReturn(
                new CreateReservationResult.InvalidSlot(), new CreateReservationResult.ProfessionalDisabled(),
                new CreateReservationResult.ProfessionalNotFound(), new CreateReservationResult.SlotAlreadyHeld(),
                new CreateReservationResult.SlotAlreadyReserved(), new CreateReservationResult.CatalogUnavailable(),
                new CreateReservationResult.CatalogFailed());

        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(InvalidSlotException.class);
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(ProfessionalDisabledException.class);
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(ProfessionalNotFoundException.class)
                .hasMessageContaining("15");
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(SlotAlreadyHeldException.class);
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(SlotAlreadyReservedException.class);
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(AgendaUnavailableException.class);
        assertThatThrownBy(() -> service().createReservation(COMANDO)).isInstanceOf(AgendaIntegrationException.class);
    }

    @Test
    void confirmar_devuelve_el_proceso_confirmado() {
        ReservationProcess proceso = ReservationProcess.builder().reservationProcessId("process-1").build();
        when(confirmUseCase.confirmReservation(CONFIRMAR)).thenReturn(new ConfirmReservationResult.Confirmed(proceso));

        assertThat(service().confirmReservation(CONFIRMAR)).isSameAs(proceso);
    }

    @Test
    void confirmar_traduce_cada_resultado_que_no_es_exito_a_su_excepcion() {
        when(confirmUseCase.confirmReservation(CONFIRMAR)).thenReturn(
                new ConfirmReservationResult.NotFound(), new ConfirmReservationResult.InvalidState(),
                new ConfirmReservationResult.HoldExpired(), new ConfirmReservationResult.SlotAlreadyReserved());

        assertThatThrownBy(() -> service().confirmReservation(CONFIRMAR)).isInstanceOf(ReservationNotFoundException.class);
        assertThatThrownBy(() -> service().confirmReservation(CONFIRMAR)).isInstanceOf(InvalidReservationStateException.class);
        assertThatThrownBy(() -> service().confirmReservation(CONFIRMAR)).isInstanceOf(HoldExpiredException.class);
        assertThatThrownBy(() -> service().confirmReservation(CONFIRMAR)).isInstanceOf(SlotAlreadyReservedException.class);
    }

    @Test
    void el_pedido_de_telefono_se_delega_y_su_resultado_se_devuelve_tal_cual() {
        PhoneRequestedEvent evento = new PhoneRequestedEvent("evt-1", "process-1", "hold-1");
        when(phoneUseCase.handlePhoneRequested(evento)).thenReturn(new PhoneRequestResult.Duplicate());

        assertThat(service().handlePhoneRequested(evento)).isInstanceOf(PhoneRequestResult.Duplicate.class);
    }

    @Test
    void enviar_telefono_devuelve_el_proceso_enviado() {
        ReservationProcess proceso = ReservationProcess.builder().reservationProcessId("process-1").build();
        when(submitPhoneUseCase.submitPhone(ENVIAR_TELEFONO)).thenReturn(new SubmitPhoneResult.Submitted(proceso));

        assertThat(service().submitPhone(ENVIAR_TELEFONO)).isSameAs(proceso);
    }

    @Test
    void enviar_telefono_traduce_cada_resultado_que_no_es_exito_a_su_excepcion() {
        when(submitPhoneUseCase.submitPhone(ENVIAR_TELEFONO)).thenReturn(
                new SubmitPhoneResult.NotFound(), new SubmitPhoneResult.InvalidState(), new SubmitPhoneResult.PhoneNotRequested(),
                new SubmitPhoneResult.HoldExpired(), new SubmitPhoneResult.InvalidPhone());

        assertThatThrownBy(() -> service().submitPhone(ENVIAR_TELEFONO)).isInstanceOf(ReservationNotFoundException.class);
        assertThatThrownBy(() -> service().submitPhone(ENVIAR_TELEFONO)).isInstanceOf(InvalidReservationStateException.class);
        assertThatThrownBy(() -> service().submitPhone(ENVIAR_TELEFONO)).isInstanceOf(InvalidReservationStateException.class)
                .hasMessageContaining("todavía no pidió");
        assertThatThrownBy(() -> service().submitPhone(ENVIAR_TELEFONO)).isInstanceOf(HoldExpiredException.class);
        assertThatThrownBy(() -> service().submitPhone(ENVIAR_TELEFONO)).isInstanceOf(InvalidPhoneNumberException.class);
    }

    private static final CancelReservationCommand CANCELAR = new CancelReservationCommand(7, "process-1", "motivo");

    @Test
    void cancelar_devuelve_el_proceso_cancelado() {
        ReservationProcess proceso = ReservationProcess.builder().reservationProcessId("process-1").build();
        when(cancelUseCase.cancelReservation(CANCELAR)).thenReturn(new CancelReservationResult.Cancelled(proceso));

        assertThat(service().cancelReservation(CANCELAR)).isSameAs(proceso);
    }

    @Test
    void cancelar_traduce_cada_resultado_que_no_es_exito_a_su_excepcion() {
        when(cancelUseCase.cancelReservation(CANCELAR)).thenReturn(
                new CancelReservationResult.NotFound(), new CancelReservationResult.InvalidState());

        assertThatThrownBy(() -> service().cancelReservation(CANCELAR)).isInstanceOf(ReservationNotFoundException.class);
        assertThatThrownBy(() -> service().cancelReservation(CANCELAR)).isInstanceOf(InvalidReservationStateException.class);
    }

    private static final ReservationStatusQuery CONSULTA = new ReservationStatusQuery(7, "process-1");

    @Test
    void consultar_el_estado_devuelve_el_proceso() {
        ReservationProcess proceso = ReservationProcess.builder().reservationProcessId("process-1").build();
        when(statusUseCase.getReservationStatus(CONSULTA)).thenReturn(new ReservationStatusResult.Found(proceso));

        assertThat(service().getReservationStatus(CONSULTA)).isSameAs(proceso);
    }

    @Test
    void consultar_el_estado_de_un_proceso_ajeno_o_inexistente_es_ReservationNotFound() {
        when(statusUseCase.getReservationStatus(CONSULTA)).thenReturn(new ReservationStatusResult.NotFound());

        assertThatThrownBy(() -> service().getReservationStatus(CONSULTA)).isInstanceOf(ReservationNotFoundException.class);
    }

    @Test
    void el_resultado_del_proceso_se_delega_y_su_resultado_se_devuelve_tal_cual() {
        AppointmentResultEvent evento = new AppointmentResultEvent.Expired("evt-1", "process-1", "hold-1");
        when(resultUseCase.handleResult(evento)).thenReturn(new AppointmentResultOutcome.Duplicate());

        assertThat(service().handleAppointmentResult(evento)).isInstanceOf(AppointmentResultOutcome.Duplicate.class);
    }
}
