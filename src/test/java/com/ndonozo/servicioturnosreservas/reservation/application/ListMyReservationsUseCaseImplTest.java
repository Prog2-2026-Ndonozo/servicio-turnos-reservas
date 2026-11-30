package com.ndonozo.servicioturnosreservas.reservation.application;

import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.application.usecases.ListMyReservationsUseCaseImpl;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ListReservationQuery;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.AppointmentQueryPort;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Listar las reservas propias (ADR-0012): el filtro por paciente y el cruce con la base local. */
@ExtendWith(MockitoExtension.class)
class ListMyReservationsUseCaseImplTest {

    private static final long USUARIO = 42;

    @Mock
    private AppointmentQueryPort catedra;
    @Mock
    private ReservationProcessRepository repository;
    @InjectMocks
    private ListMyReservationsUseCaseImpl useCase;

    private static Appointment reserva(String processId, String paciente) {
        return new Appointment(8251L, processId, paciente, LocalDate.of(2026, 11, 30), LocalTime.of(9, 30),
                LocalTime.of(10, 0), 15, "Ana", "Gomez", AppointmentStatus.CONFIRMED,
                Instant.parse("2026-11-30T14:35:00Z"), Instant.parse("2026-11-30T14:36:00Z"), null);
    }

    private static AppointmentPage pagina(Appointment... reservas) {
        return new AppointmentPage(List.of(reservas), 0, 20, reservas.length);
    }

    private static ListReservationQuery consulta() {
        return new ListReservationQuery(USUARIO, null, 0, 20);
    }

    @Test
    void le_pide_a_la_catedra_solo_las_del_paciente_del_usuario_con_el_estado_y_la_pagina() {
        when(catedra.findByPatient("user-42", AppointmentStatus.CONFIRMED, 2, 10))
                .thenReturn(new AppointmentPage(List.of(), 2, 10, 0));

        useCase.listMyReservations(new ListReservationQuery(USUARIO, AppointmentStatus.CONFIRMED, 2, 10));

        verify(catedra).findByPatient("user-42", AppointmentStatus.CONFIRMED, 2, 10);
    }

    @Test
    void devuelve_las_reservas_que_son_del_usuario_con_la_pagina_y_el_total_de_la_catedra() {
        Appointment propia = reserva("process-1", "user-42");
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt()))
                .thenReturn(new AppointmentPage(List.of(propia), 0, 20, 35));
        when(repository.findOwnedProcessIds(eq(USUARIO), any())).thenReturn(Set.of("process-1"));

        AppointmentPage resultado = useCase.listMyReservations(consulta());

        assertThat(resultado.items()).containsExactly(propia);
        assertThat(resultado.page()).isZero();
        assertThat(resultado.size()).isEqualTo(20);
        assertThat(resultado.totalElements()).isEqualTo(35);
    }

    @Test
    void descarta_lo_que_la_catedra_devuelve_de_otro_paciente_aunque_exista_en_la_base() {
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt()))
                .thenReturn(pagina(reserva("process-1", "user-42"), reserva("process-2", "user-7")));
        when(repository.findOwnedProcessIds(eq(USUARIO), any())).thenReturn(Set.of("process-1", "process-2"));

        assertThat(useCase.listMyReservations(consulta()).items())
                .extracting(Appointment::reservationProcessId).containsExactly("process-1");
    }

    @Test
    void descarta_una_reserva_del_mismo_user_id_que_no_existe_en_esta_base_por_haberse_recreado() {
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt()))
                .thenReturn(pagina(reserva("process-1", "user-42"), reserva("process-viejo", "user-42")));
        when(repository.findOwnedProcessIds(eq(USUARIO), any())).thenReturn(Set.of("process-1"));

        assertThat(useCase.listMyReservations(consulta()).items())
                .extracting(Appointment::reservationProcessId).containsExactly("process-1");
    }

    @Test
    void consulta_la_base_con_los_identificadores_de_proceso_de_la_pagina() {
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt()))
                .thenReturn(pagina(reserva("process-1", "user-42"), reserva("process-2", "user-42")));
        when(repository.findOwnedProcessIds(eq(USUARIO), any())).thenReturn(Set.of());

        useCase.listMyReservations(consulta());

        verify(repository).findOwnedProcessIds(USUARIO, List.of("process-1", "process-2"));
    }

    @Test
    void sin_reservas_no_consulta_la_base() {
        AppointmentPage vacia = new AppointmentPage(List.of(), 0, 20, 0);
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt())).thenReturn(vacia);

        assertThat(useCase.listMyReservations(consulta())).isEqualTo(vacia);
        verifyNoInteractions(repository);
    }

    @Test
    void si_la_catedra_falla_la_excepcion_sale_sin_consultar_la_base() {
        when(catedra.findByPatient(any(), any(), anyInt(), anyInt()))
                .thenThrow(new CatedraUnavailableException("sin conexión"));

        assertThatThrownBy(() -> useCase.listMyReservations(consulta())).isInstanceOf(CatedraUnavailableException.class);
        verifyNoInteractions(repository);
    }
}
