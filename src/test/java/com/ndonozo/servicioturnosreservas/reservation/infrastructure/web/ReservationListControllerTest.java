package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web;

import com.ndonozo.servicioturnosreservas.config.GlobalExceptionHandler;
import com.ndonozo.servicioturnosreservas.config.ProblemJsonSecurityHandlers;
import com.ndonozo.servicioturnosreservas.config.SecurityConfig;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.application.service.ReservationService;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ListReservationQuery;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.controller.ReservationController;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.exception.ReservationExceptionHandler;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.mapper.ReservationDtoMapper;
import com.ndonozo.servicioturnosreservas.user.domain.model.User;
import com.ndonozo.servicioturnosreservas.user.infrastructure.security.JwtTokenIssuer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contrato REST de listar las reservas propias hacia KMP: parámetros, respuesta, errores y protección con JWT. */
@WebMvcTest(ReservationController.class)
@Import({SecurityConfig.class, ProblemJsonSecurityHandlers.class, ReservationDtoMapper.class,
        ReservationExceptionHandler.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "app.security.jwt.secret=" + ReservationListControllerTest.SECRETO)
class ReservationListControllerTest {

    // 64 bytes en Base64, solo para pruebas
    static final String SECRETO =
            "BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBw==";
    private static final String RUTA = "/api/reservations";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReservationService service;

    private ResultActions listar(String consulta) throws Exception {
        return mockMvc.perform(get(RUTA + consulta).header(HttpHeaders.AUTHORIZATION, "Bearer " + token()));
    }

    private static AppointmentPage pagina() {
        return new AppointmentPage(List.of(new Appointment(8251L, "process-a92b47d0", "user-42", LocalDate.of(2026, 11, 30),
                LocalTime.of(9, 30), LocalTime.of(10, 0), 15, "Ana", "Gomez", AppointmentStatus.CONFIRMED,
                Instant.parse("2026-11-30T14:35:00Z"), Instant.parse("2026-11-30T14:36:00Z"), null)), 0, 20, 1);
    }

    private ListReservationQuery consultaEnviada() {
        var captor = forClass(ListReservationQuery.class);
        verify(service).listMyReservations(captor.capture());
        return captor.getValue();
    }

    @Test
    void responde_200_con_las_reservas_la_pagina_y_el_total() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].reservationId").value(8251))
                .andExpect(jsonPath("$.items[0].reservationProcessId").value("process-a92b47d0"))
                .andExpect(jsonPath("$.items[0].appointmentDate").value("2026-11-30"))
                .andExpect(jsonPath("$.items[0].startTime").value("09:30:00"))
                .andExpect(jsonPath("$.items[0].endTime").value("10:00:00"))
                .andExpect(jsonPath("$.items[0].professionalId").value(15))
                .andExpect(jsonPath("$.items[0].professionalFirstName").value("Ana"))
                .andExpect(jsonPath("$.items[0].professionalLastName").value("Gomez"))
                .andExpect(jsonPath("$.items[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-11-30T14:35:00Z"))
                .andExpect(jsonPath("$.items[0].confirmedAt").value("2026-11-30T14:36:00Z"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void la_respuesta_no_trae_ni_el_telefono_ni_los_datos_del_paciente_ni_el_paciente_externo() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("")
                .andExpect(jsonPath("$.items[0].patientPhone").doesNotExist())
                .andExpect(jsonPath("$.items[0].patientFirstName").doesNotExist())
                .andExpect(jsonPath("$.items[0].externalPatientId").doesNotExist())
                .andExpect(content().string(not(containsString("user-42"))));
    }

    @Test
    void una_lista_vacia_es_un_200() throws Exception {
        when(service.listMyReservations(any())).thenReturn(new AppointmentPage(List.of(), 0, 20, 0));

        listar("").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void sin_parametros_pide_la_pagina_0_de_20_sin_filtrar_por_estado_y_el_usuario_sale_del_token() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("").andExpect(status().isOk());

        assertThat(consultaEnviada()).isEqualTo(new ListReservationQuery(42, null, 0, 20));
    }

    @Test
    void el_estado_la_pagina_y_el_tamano_llegan_al_servicio() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("?status=CANCELLED&page=3&size=50").andExpect(status().isOk());

        assertThat(consultaEnviada()).isEqualTo(new ListReservationQuery(42, AppointmentStatus.CANCELLED, 3, 50));
    }

    @Test
    void el_usuario_no_puede_elegir_de_quien_son_las_reservas_con_un_parametro() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("?userId=7&externalPatientId=user-7").andExpect(status().isOk());

        assertThat(consultaEnviada().userId()).isEqualTo(42);
    }

    @Test
    void un_estado_que_no_existe_es_400_validation_error_y_no_llama_al_servicio() throws Exception {
        listar("?status=ARCHIVADA")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("status"));
        verifyNoInteractions(service);
    }

    @Test
    void una_pagina_o_un_tamano_fuera_de_rango_es_400_validation_error() throws Exception {
        for (String consulta : List.of("?page=-1", "?size=0", "?size=101", "?page=abc", "?size=abc")) {
            listar(consulta).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void el_tamano_maximo_100_es_valido() throws Exception {
        when(service.listMyReservations(any())).thenReturn(pagina());

        listar("?size=100").andExpect(status().isOk());
    }

    @Test
    void sin_token_es_401_y_no_llama_al_servicio() throws Exception {
        mockMvc.perform(get(RUTA)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        verifyNoInteractions(service);
    }

    @Test
    void con_un_token_invalido_es_401() throws Exception {
        mockMvc.perform(get(RUTA).header(HttpHeaders.AUTHORIZATION, "Bearer no-es-un-jwt"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void la_catedra_caida_es_503_catedra_unavailable() throws Exception {
        when(service.listMyReservations(any())).thenThrow(new CatedraUnavailableException("sin conexión"));

        listar("").andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("CATEDRA_UNAVAILABLE"));
    }

    @Test
    void un_error_de_integracion_con_la_catedra_es_502_catedra_error() throws Exception {
        when(service.listMyReservations(any())).thenThrow(new CatedraIntegrationException("contrato roto"));

        listar("").andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("CATEDRA_ERROR"))
                .andExpect(content().string(not(containsString("contrato roto"))));
    }

    private static String token() {
        User ana = User.builder().id(42L).login("ana").authorities(Set.of(User.ROLE_USER)).build();
        return new JwtTokenIssuer(SECRETO, Duration.ofHours(1)).issue(ana).value();
    }
}
