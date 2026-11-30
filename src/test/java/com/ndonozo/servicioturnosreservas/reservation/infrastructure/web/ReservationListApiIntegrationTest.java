package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.jayway.jsonpath.JsonPath;
import com.ndonozo.servicioturnosreservas.support.TestRsaKeys;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Listar las reservas propias de punta a punta: Spring completo, PostgreSQL real, JWT real y la cátedra simulada con
 * WireMock. Comprueba el aislamiento entre usuarios (ADR-0012) aunque la cátedra devuelva reservas de otros.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestPropertySource(properties = {
        "app.security.jwt.secret=" + ReservationListApiIntegrationTest.SECRETO,
        "app.catalog.read-timeout=500ms",
        "app.catedra.read-timeout=500ms"})
class ReservationListApiIntegrationTest {

    // 64 bytes en Base64, solo para pruebas
    static final String SECRETO =
            "BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBw==";
    private static final String JWT_DE_LA_CATEDRA = "jwt-de-la-catedra-de-prueba";
    private static final String RESERVAS = "/api/reservations";
    private static final String CATEDRA_RUTA = "/api/appointments";

    static final WireMockServer CATALOGO = new WireMockServer(WireMockConfiguration.options().dynamicPort());
    static final WireMockServer CATEDRA = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        CATALOGO.start();
        CATEDRA.start();
    }

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registry) {
        registry.add("app.catalog.jwt.private-key-file", () -> TestRsaKeys.privateKeyPemFile().toString());
        registry.add("app.catalog.base-url", () -> "http://localhost:" + CATALOGO.port());
        registry.add("app.catedra.base-url", () -> "http://localhost:" + CATEDRA.port());
        registry.add("app.catedra.jwt", () -> JWT_DE_LA_CATEDRA);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String tokenDeAna;
    private String tokenDeBeto;
    private long idDeAna;
    private long idDeBeto;

    @BeforeEach
    void dosUsuariosLogueadosYSistemasLimpios() throws Exception {
        CATEDRA.resetAll();
        jdbc.update("DELETE FROM reservation_process");
        tokenDeAna = tokenDe("ana");
        tokenDeBeto = tokenDe("beto");
        idDeAna = jdbc.queryForObject("SELECT id FROM app_user WHERE login = 'ana'", Long.class);
        idDeBeto = jdbc.queryForObject("SELECT id FROM app_user WHERE login = 'beto'", Long.class);
    }

    @AfterAll
    static void apagaLosSistemas() {
        CATALOGO.stop();
        CATEDRA.stop();
    }

    private String tokenDe(String login) throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/api/register").contentType(MediaType.APPLICATION_JSON).content(
                "{\"login\":\"" + login + "\",\"password\":\"clave1234\",\"email\":\"" + login
                        + "@correo.com\",\"langKey\":\"es\"}"));
        String cuerpo = mockMvc.perform(MockMvcRequestBuilders.post("/api/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + login + "\",\"password\":\"clave1234\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(cuerpo, "$.id_token");
    }

    private void procesoLocal(long userId, String processId) {
        jdbc.update("""
                INSERT INTO reservation_process (user_id, reservation_process_id, hold_id, professional_id, slot_date,
                    slot_start_time, external_patient_id, status, expires_at)
                VALUES (?, ?, ?, 15, '2027-03-01', '09:30', ?, 'CONFIRMED', now())""",
                userId, processId, "hold-" + processId, "user-" + userId);
    }

    private static String reserva(String processId, long pacienteId) {
        return """
                {"reservationId":8251,"reservationProcessId":"%s","externalPatientId":"user-%d",
                 "appointmentDate":"2027-03-01","startTime":"09:30:00","endTime":"10:00:00","professionalId":15,
                 "professionalFirstName":"Ana","professionalLastName":"Gomez","patientFirstName":"Juan",
                 "patientLastName":"Perez","patientPhone":"+5492615551234","status":"CONFIRMED",
                 "createdAt":"2027-02-20T14:35:00Z","confirmedAt":"2027-02-20T14:36:00Z","cancelledAt":null,
                 "cancellationReason":null}""".formatted(processId, pacienteId);
    }

    private void catedraResponde(int estado, String cuerpo, String total) {
        var respuesta = aResponse().withStatus(estado).withHeader("Content-Type", "application/json").withBody(cuerpo);
        if (total != null) {
            respuesta.withHeader("X-Total-Count", total);
        }
        CATEDRA.stubFor(get(urlPathEqualTo(CATEDRA_RUTA)).willReturn(respuesta));
    }

    private ResultActions listar(String token, String consulta) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get(RESERVAS + consulta)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    @Test
    void lista_las_reservas_del_usuario_pidiendole_a_la_catedra_su_paciente_con_el_jwt_tecnico() throws Exception {
        procesoLocal(idDeAna, "process-ana");
        catedraResponde(200, "[" + reserva("process-ana", idDeAna) + "]", "1");

        listar(tokenDeAna, "?status=CONFIRMED&page=0&size=5")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].reservationProcessId").value("process-ana"))
                .andExpect(jsonPath("$.items[0].professionalLastName").value("Gomez"))
                .andExpect(jsonPath("$.items[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(1));

        CATEDRA.verify(getRequestedFor(urlPathEqualTo(CATEDRA_RUTA))
                .withQueryParam("externalPatientId", equalTo("user-" + idDeAna))
                .withQueryParam("status", equalTo("CONFIRMED"))
                .withQueryParam("page", equalTo("0"))
                .withQueryParam("size", equalTo("5"))
                .withHeader("Authorization", equalTo("Bearer " + JWT_DE_LA_CATEDRA)));
    }

    @Test
    void la_respuesta_no_trae_el_telefono_ni_los_datos_del_paciente() throws Exception {
        procesoLocal(idDeAna, "process-ana");
        catedraResponde(200, "[" + reserva("process-ana", idDeAna) + "]", "1");

        listar(tokenDeAna, "").andExpect(status().isOk())
                .andExpect(content().string(not(containsString("+5492615551234"))))
                .andExpect(content().string(not(containsString("patientPhone"))))
                .andExpect(content().string(not(containsString("Juan"))))
                .andExpect(content().string(not(containsString("JWT"))));
    }

    @Test
    void cada_usuario_ve_solo_sus_reservas_aunque_la_catedra_devuelva_las_de_los_dos() throws Exception {
        procesoLocal(idDeAna, "process-ana");
        procesoLocal(idDeBeto, "process-beto");
        catedraResponde(200, "[" + reserva("process-ana", idDeAna) + "," + reserva("process-beto", idDeBeto) + "]", "2");

        listar(tokenDeAna, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].reservationProcessId").value("process-ana"));
        listar(tokenDeBeto, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].reservationProcessId").value("process-beto"));
    }

    @Test
    void no_muestra_una_reserva_de_la_catedra_que_dice_ser_del_usuario_pero_esta_base_no_conoce() throws Exception {
        // Caso de la base recreada: la cátedra conserva un "user-<id>" anterior que ahora corresponde a otra persona.
        catedraResponde(200, "[" + reserva("process-de-la-base-anterior", idDeAna) + "]", "1");

        listar(tokenDeAna, "").andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(content().string(not(containsString("process-de-la-base-anterior"))));
    }

    @Test
    void no_muestra_una_reserva_que_esta_base_asigna_a_otro_usuario_aunque_la_catedra_la_ponga_a_su_nombre() throws Exception {
        procesoLocal(idDeBeto, "process-beto");
        catedraResponde(200, "[" + reserva("process-beto", idDeAna) + "]", "1");

        listar(tokenDeAna, "").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void una_lista_vacia_de_la_catedra_es_un_200_con_total_cero() throws Exception {
        catedraResponde(200, "[]", "0");

        listar(tokenDeAna, "").andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void sin_token_es_401() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get(RESERVAS)).andExpect(status().isUnauthorized());
        CATEDRA.verify(0, getRequestedFor(urlPathEqualTo(CATEDRA_RUTA)));
    }

    @Test
    void un_parametro_invalido_es_400_y_no_llama_a_la_catedra() throws Exception {
        listar(tokenDeAna, "?size=1000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        CATEDRA.verify(0, getRequestedFor(urlPathEqualTo(CATEDRA_RUTA)));
    }

    @Test
    void la_catedra_caida_es_503_catedra_unavailable() throws Exception {
        catedraResponde(500, "{}", null);

        listar(tokenDeAna, "").andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("CATEDRA_UNAVAILABLE"));
    }

    @Test
    void un_401_de_la_catedra_es_502_catedra_error() throws Exception {
        catedraResponde(401, "{\"code\":\"UNAUTHORIZED\"}", null);

        listar(tokenDeAna, "").andExpect(status().isBadGateway()).andExpect(jsonPath("$.code").value("CATEDRA_ERROR"))
                .andExpect(content().string(not(containsString(JWT_DE_LA_CATEDRA))));
    }
}
