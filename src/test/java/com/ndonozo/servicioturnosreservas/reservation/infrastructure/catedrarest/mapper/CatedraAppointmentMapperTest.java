package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.mapper;

import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentListResponse;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentResponse;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatedraAppointmentMapperTest {

    private final CatedraAppointmentMapper mapper = new CatedraAppointmentMapper();

    private static AppointmentResponse completa() {
        return new AppointmentResponse(8251L, "process-1", "user-42", LocalDate.of(2026, 11, 30), LocalTime.of(9, 30),
                LocalTime.of(10, 0), 15L, "Ana", "Gomez", AppointmentStatus.CONFIRMED,
                Instant.parse("2026-11-30T14:35:00Z"), Instant.parse("2026-11-30T14:36:00Z"), null);
    }

    @Test
    void arma_la_pagina_con_lo_pedido_y_el_total_de_la_catedra() {
        AppointmentPage pagina = mapper.toDomain(new AppointmentListResponse(List.of(completa()), 35), 2, 10);

        assertThat(pagina.page()).isEqualTo(2);
        assertThat(pagina.size()).isEqualTo(10);
        assertThat(pagina.totalElements()).isEqualTo(35);
        Appointment reserva = pagina.items().getFirst();
        assertThat(reserva.reservationProcessId()).isEqualTo("process-1");
        assertThat(reserva.externalPatientId()).isEqualTo("user-42");
        assertThat(reserva.professionalId()).isEqualTo(15);
        assertThat(reserva.status()).isEqualTo(AppointmentStatus.CONFIRMED);
    }

    @Test
    void el_id_de_la_reserva_puede_faltar_mientras_el_telefono_esta_pendiente() {
        AppointmentResponse pendiente = new AppointmentResponse(null, "process-1", "user-42", LocalDate.of(2026, 11, 30),
                LocalTime.of(9, 30), LocalTime.of(10, 0), 15L, "Ana", "Gomez", AppointmentStatus.PHONE_PENDING,
                Instant.parse("2026-11-30T14:35:00Z"), null, null);

        assertThat(mapper.toDomain(new AppointmentListResponse(List.of(pendiente), 1), 0, 20).items().getFirst()
                .reservationId()).isNull();
    }

    @Test
    void una_reserva_sin_las_claves_para_asociarla_es_un_error_de_integracion() {
        AppointmentResponse sinProceso = new AppointmentResponse(1L, null, "user-42", null, null, null, 15L, null, null,
                AppointmentStatus.CONFIRMED, null, null, null);
        AppointmentResponse sinPaciente = new AppointmentResponse(1L, "process-1", null, null, null, null, 15L, null, null,
                AppointmentStatus.CONFIRMED, null, null, null);
        AppointmentResponse sinEstado = new AppointmentResponse(1L, "process-1", "user-42", null, null, null, 15L, null,
                null, null, null, null, null);
        AppointmentResponse sinProfesional = new AppointmentResponse(1L, "process-1", "user-42", null, null, null, null,
                null, null, AppointmentStatus.CONFIRMED, null, null, null);

        for (AppointmentResponse incompleta : List.of(sinProceso, sinPaciente, sinEstado, sinProfesional)) {
            assertThatThrownBy(() -> mapper.toDomain(new AppointmentListResponse(List.of(incompleta), 1), 0, 20))
                    .isInstanceOf(CatedraIntegrationException.class);
        }
    }
}
