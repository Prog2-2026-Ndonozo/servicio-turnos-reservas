package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.client;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentListResponse;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.AppointmentResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Listar reservas contra un servidor HTTP real (WireMock): pedido, lectura de la respuesta y traducción de errores. */
class CatedraAppointmentRestClientWireMockTest {

    private static final String RUTA = "/api/appointments";
    private static final String UNA_RESERVA = """
            [{"reservationId":8251,"reservationProcessId":"process-a92b47d0","externalPatientId":"user-42",
              "appointmentDate":"2026-11-30","startTime":"09:30:00","endTime":"10:00:00","professionalId":15,
              "professionalFirstName":"Ana","professionalLastName":"Gomez","patientFirstName":"Juan",
              "patientLastName":"Perez","patientPhone":"+5492615551234","status":"CONFIRMED",
              "createdAt":"2026-11-30T14:35:00Z","confirmedAt":"2026-11-30T14:36:00Z","cancelledAt":null,
              "cancellationReason":null}]""";

    private WireMockServer catedra;

    @BeforeEach
    void arrancaLaCatedraSimulada() {
        catedra = new WireMockServer(WireMockConfiguration.options().dynamicPort());
        catedra.start();
    }

    @AfterEach
    void apagaLaCatedraSimulada() {
        catedra.stop();
    }

    private CatedraAppointmentRestClient client(Duration lectura) {
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(lectura);
        return new CatedraAppointmentRestClient(RestClient.builder().baseUrl("http://localhost:" + catedra.port())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer jwt-tecnico").requestFactory(factory).build());
    }

    private void responde(int estado, String cuerpo, String total) {
        var respuesta = aResponse().withStatus(estado).withHeader("Content-Type", "application/json").withBody(cuerpo);
        if (total != null) {
            respuesta.withHeader("X-Total-Count", total);
        }
        catedra.stubFor(get(urlPathEqualTo(RUTA)).willReturn(respuesta));
    }

    private AppointmentListResponse lista() {
        return client(Duration.ofSeconds(2)).list("user-42", null, 0, 20);
    }

    @Test
    void pide_las_reservas_del_paciente_con_la_pagina_y_el_jwt_tecnico() {
        responde(200, UNA_RESERVA, "1");

        client(Duration.ofSeconds(2)).list("user-42", AppointmentStatus.CONFIRMED, 2, 10);

        catedra.verify(getRequestedFor(urlPathEqualTo(RUTA))
                .withQueryParam("externalPatientId", equalTo("user-42"))
                .withQueryParam("status", equalTo("CONFIRMED"))
                .withQueryParam("page", equalTo("2"))
                .withQueryParam("size", equalTo("10"))
                .withHeader("Authorization", equalTo("Bearer jwt-tecnico")));
    }

    @Test
    void sin_estado_no_manda_el_parametro_status() {
        responde(200, "[]", "0");

        lista();

        catedra.verify(getRequestedFor(urlPathEqualTo(RUTA)).withoutQueryParam("status"));
    }

    @Test
    void lee_la_reserva_y_el_total_del_header() {
        responde(200, UNA_RESERVA, "35");

        AppointmentListResponse respuesta = lista();

        assertThat(respuesta.totalCount()).isEqualTo(35);
        assertThat(respuesta.appointments()).hasSize(1);
        AppointmentResponse reserva = respuesta.appointments().getFirst();
        assertThat(reserva.reservationId()).isEqualTo(8251L);
        assertThat(reserva.reservationProcessId()).isEqualTo("process-a92b47d0");
        assertThat(reserva.externalPatientId()).isEqualTo("user-42");
        assertThat(reserva.appointmentDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(reserva.startTime()).isEqualTo(LocalTime.of(9, 30));
        assertThat(reserva.endTime()).isEqualTo(LocalTime.of(10, 0));
        assertThat(reserva.professionalId()).isEqualTo(15L);
        assertThat(reserva.professionalLastName()).isEqualTo("Gomez");
        assertThat(reserva.status()).isEqualTo(AppointmentStatus.CONFIRMED);
        assertThat(reserva.confirmedAt()).isEqualTo(Instant.parse("2026-11-30T14:36:00Z"));
        assertThat(reserva.cancelledAt()).isNull();
    }

    @Test
    void ignora_el_telefono_y_los_datos_del_paciente_que_trae_la_catedra() {
        responde(200, UNA_RESERVA, "1");

        // El DTO ni siquiera tiene esos campos: el teléfono nunca entra al programa.
        assertThat(AppointmentResponse.class.getRecordComponents())
                .extracting(java.lang.reflect.RecordComponent::getName)
                .doesNotContain("patientPhone", "patientFirstName", "patientLastName");
        assertThat(lista().appointments()).hasSize(1);
    }

    @Test
    void una_lista_vacia_es_una_respuesta_valida() {
        responde(200, "[]", "0");

        AppointmentListResponse respuesta = lista();

        assertThat(respuesta.appointments()).isEmpty();
        assertThat(respuesta.totalCount()).isZero();
    }

    @Test
    void sin_el_header_x_total_count_es_un_error_de_integracion() {
        responde(200, "[]", null);

        assertThatThrownBy(this::lista).isInstanceOf(CatedraIntegrationException.class)
                .hasMessageContaining("X-Total-Count");
    }

    @Test
    void un_x_total_count_que_no_es_un_numero_es_un_error_de_integracion() {
        responde(200, "[]", "muchos");

        assertThatThrownBy(this::lista).isInstanceOf(CatedraIntegrationException.class);
    }

    @Test
    void un_estado_que_no_conoce_es_un_error_de_integracion() {
        responde(200, UNA_RESERVA.replace("CONFIRMED", "ARCHIVADA"), "1");

        assertThatThrownBy(this::lista).isInstanceOf(CatedraIntegrationException.class);
    }

    @Test
    void un_cuerpo_que_no_es_una_lista_es_un_error_de_integracion() {
        responde(200, "{\"error\":true}", "1");

        assertThatThrownBy(this::lista).isInstanceOf(CatedraIntegrationException.class);
    }

    @Test
    void los_errores_4xx_son_un_error_de_integracion() {
        for (int estado : new int[]{400, 401, 403}) {
            responde(estado, "{\"code\":\"X\"}", null);

            assertThatThrownBy(this::lista).as("HTTP " + estado)
                    .isInstanceOf(CatedraIntegrationException.class).hasMessageContaining(String.valueOf(estado));
        }
    }

    @Test
    void un_5xx_es_la_catedra_no_disponible() {
        responde(503, "{}", null);

        assertThatThrownBy(this::lista).isInstanceOf(CatedraUnavailableException.class);
    }

    @Test
    void pasarse_del_tiempo_de_espera_es_la_catedra_no_disponible() {
        catedra.stubFor(get(urlPathEqualTo(RUTA)).willReturn(aResponse().withStatus(200).withFixedDelay(1500)
                .withHeader("X-Total-Count", "0").withBody("[]")));

        assertThatThrownBy(() -> client(Duration.ofMillis(300)).list("user-42", null, 0, 20))
                .isInstanceOf(CatedraUnavailableException.class);
    }

    @Test
    void sin_conexion_es_la_catedra_no_disponible() {
        CatedraAppointmentRestClient client = client(Duration.ofSeconds(2));
        catedra.stop();

        assertThatThrownBy(() -> client.list("user-42", null, 0, 20)).isInstanceOf(CatedraUnavailableException.class);
    }
}
