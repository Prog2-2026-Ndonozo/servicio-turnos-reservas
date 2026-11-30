package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.client;

import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentStatus;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;


@Component
@RequiredArgsConstructor
public class CatedraAppointmentRestClient {
    private static final String TOTAL_COUNT = "X-Total-Count";
    private static final String NOT_CANCELLABLE= "RESERVATION_NOT_CANCELLABLE";

    // Bean compartido de config/: ya lleva la URL base, los tiempos de espera y el JWT técnico.
    private final RestClient restClient;

    /** Una consulta de solo lectura: un solo intento. {@code status} es opcional. */
    public AppointmentListResponse list(String externalPatientId, AppointmentStatus status, int page, int size) {
        try {
            ResponseEntity<List<AppointmentResponse>> response = restClient.get()
                    .uri(uri -> {
                        uri.path("/api/appointments")
                                .queryParam("externalPatientId", externalPatientId)
                                .queryParam("page", page)
                                .queryParam("size", size);
                        if (status != null) {
                            uri.queryParam("status", status.name());
                        }
                        return uri.build();
                    })
                    .retrieve()
                    .toEntity(new ParameterizedTypeReference<>() {
                    });
            List<AppointmentResponse> body = response.getBody();
            if (body == null) {
                throw new CatedraIntegrationException("La cátedra respondió sin la lista de reservas");
            }
            return new AppointmentListResponse(body, totalCount(response));
        } catch (HttpClientErrorException e) {
            // 400, 401 y 403: el pedido ya se validó y el JWT técnico no se renueva, así que es un error de integración.
            throw new CatedraIntegrationException("La cátedra respondió HTTP " + e.getStatusCode().value()
                    + ": el pedido de reservas no cumple su contrato o el JWT técnico no es válido", e);
        } catch (HttpServerErrorException e) {
            throw new CatedraUnavailableException("La cátedra respondió HTTP " + e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            throw new CatedraUnavailableException("No se pudo hablar con la cátedra: " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw new CatedraIntegrationException("No se pudo leer la respuesta de la cátedra", e);
        }
    }

    // I §11 promete el header X-Total-Count: si falta o no es un número, la respuesta no cumple el contrato.
    private static long totalCount(ResponseEntity<?> response) {
        String header = response.getHeaders().getFirst(TOTAL_COUNT);
        try {
            return Long.parseLong(header);
        } catch (NumberFormatException e) {
            throw new CatedraIntegrationException("La cátedra respondió sin un X-Total-Count válido");
        }
    }

    public CancelAppointmentResponse cancel(String reservationProcessId, CancelAppointmentRequest request){
        try{
            CancelAppointmentResponse body = restClient.post().uri("/api/appointments/{reservationProcessId}/cancel", reservationProcessId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(CancelAppointmentResponse.class);
            if (body == null || !"CANCELLED".equals(body.status())){
                throw new CatedraIntegrationException("La catedra respondio una cancelacion vacia o en otro estado");
            }
            return body;
        } catch (HttpClientErrorException e) {
            String code = problemCode(e);
            if (NOT_CANCELLABLE.equals(code)) {
                throw new CatedraAppointmentNotCancellableException();
            }
            throw new CatedraIntegrationException("La cátedra respondió HTTP " + e.getStatusCode().value()
                    + (code == null ? "" : " (" + code + ")") + " al cancelar", e);
        } catch (HttpServerErrorException e) {
            throw new CatedraUnavailableException("La cátedra respondió HTTP " + e.getStatusCode().value(), e);
        } catch (ResourceAccessException e) {
            // Sin conexión o tiempo de espera agotado: no se sabe si la cancelación se hizo.
            throw new CatedraUnavailableException("No se pudo hablar con la cátedra: " + e.getMessage(), e);
        } catch (RestClientException e) {
            throw new CatedraIntegrationException("No se pudo leer la respuesta de la cátedra", e);
        }
    }
    private static String problemCode(HttpClientErrorException e){
        try {
            CatedraProblem problem = e.getResponseBodyAs(CatedraProblem.class);
            return problem == null ? null : problem.code();

        }catch(RuntimeException ignorend){
            return null;
        }
    }




}