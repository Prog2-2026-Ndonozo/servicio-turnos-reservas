package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.controller;

import com.ndonozo.servicioturnosreservas.reservation.application.service.ReservationService;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto.*;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.mapper.ReservationDtoMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@Tag(name = "Reservas", description = "Inicio de la reserva de un turno. Turnos valida el turno con el catálogo y le "
        + "pide a la cátedra que lo retenga unos minutos; los pasos siguientes confirman la reserva")
public class ReservationController {
    private final ReservationService reservationService;
    private final ReservationDtoMapper mapper;

    @Operation(summary = "Reserva un turno (crea el hold)",
            description = "Retiene el turno para el usuario autenticado hasta expiresAt. Si el turno no existe en la agenda "
                    + "vigente del profesional, ya empezó o no está alineado con sus horarios, responde INVALID_SLOT. "
                    + "No se reintenta solo: ante un 503 el usuario decide si repite.")
    @ApiResponse(responseCode = "201", description = "Turno retenido; el proceso queda en estado HELD")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (VALIDATION_ERROR, MALFORMED_REQUEST), turno fuera de la "
            + "agenda (INVALID_SLOT) o profesional deshabilitado (PROFESSIONAL_DISABLED)")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "404", description = "El profesional no existe (PROFESSIONAL_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "El turno ya está retenido (SLOT_ALREADY_HELD) o reservado (SLOT_ALREADY_RESERVED)")
    @ApiResponse(responseCode = "502", description = "Error de integración con el catálogo o la cátedra (CATALOG_ERROR, CATEDRA_ERROR)")
    @ApiResponse(responseCode = "503", description = "El catálogo o la cátedra no están disponibles (CATALOG_UNAVAILABLE, CATEDRA_UNAVAILABLE)")
    @PostMapping("/reservations")







    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateReservationRequest request) {
        return mapper.toResponse(reservationService.createReservation(mapper.toCommand(userId(jwt), request)));
    }



    @Operation(summary = "Consulta el estado de una reserva propia",
            description = "Devuelve el estado local del proceso, hasta cuándo vale y, si la cátedra rechazó el teléfono, el motivo "
                    + "(rejectionReason con el proceso en WAITING_FOR_PHONE): la app debe pedir otro teléfono. Se consulta cada pocos "
                    + "segundos tras enviar el teléfono. Solo lee la base local, sin llamar a la cátedra.")
    @ApiResponse(responseCode = "200", description = "Estado actual del proceso")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "404", description = "La reserva no existe o no es del usuario (RESERVATION_NOT_FOUND)")
    @GetMapping("/reservations/{reservationProcessId}")
    public ReservationStatusResponse status(@AuthenticationPrincipal Jwt jwt, @PathVariable String reservationProcessId) {
        return mapper.toStatusResponse(reservationService.getReservationStatus(mapper.toStatusQuery(userId(jwt), reservationProcessId)));
    }

    @Operation(summary = "Confirma el turno retenido",
            description = "Confirma inicialmente el hold con el nombre y el apellido del paciente. Si el proceso ya esperaba el "
                    + "teléfono, responde igual (es idempotente). Pasado expiresAt no se puede confirmar. No se reintenta solo: "
                    + "ante un 503 el usuario repite y la cátedra informa si ya estaba confirmado.")
    @ApiResponse(responseCode = "202", description = "Confirmación aceptada; el proceso queda en WAITING_FOR_PHONE")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (VALIDATION_ERROR, MALFORMED_REQUEST)")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "404", description = "La reserva no existe o no es del usuario (RESERVATION_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "El turno venció (HOLD_EXPIRED), ya lo reservó otro (SLOT_ALREADY_RESERVED) "
            + "o el proceso no está en un estado que se pueda confirmar (INVALID_RESERVATION_STATE)")
    @ApiResponse(responseCode = "502", description = "Error de integración con la cátedra (CATEDRA_ERROR)")
    @ApiResponse(responseCode = "503", description = "La cátedra no está disponible (CATEDRA_UNAVAILABLE)")
    @PostMapping("/reservations/{reservationProcessId}/confirm")



    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReservationResponse confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable String reservationProcessId,
                                       @Valid @RequestBody ConfirmReservationRequest request) {
        return mapper.toResponse(reservationService.confirmReservation(
                mapper.toCommand(userId(jwt), reservationProcessId, request)));
    }

    @Operation(summary = "Envía el teléfono del paciente",
            description = "Responde el pedido de teléfono de la cátedra. El resultado (confirmada, teléfono rechazado, vencida o "
                    + "inválida) llega después por Kafka y se refleja en el estado de la reserva. Si el teléfono es rechazado, "
                    + "el proceso vuelve a WAITING_FOR_PHONE y se puede enviar otro hasta expiresAt. Si la cátedra todavía no "
                    + "pidió el teléfono, repetí en unos segundos. No se reintenta solo.")
    @ApiResponse(responseCode = "202", description = "Teléfono enviado; el proceso queda en PHONE_SUBMITTED")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (VALIDATION_ERROR, MALFORMED_REQUEST) o teléfono con "
            + "formato inválido (INVALID_PHONE_NUMBER)")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "404", description = "La reserva no existe o no es del usuario (RESERVATION_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "El turno venció (HOLD_EXPIRED), el proceso no espera un teléfono o la "
            + "cátedra todavía no lo pidió (INVALID_RESERVATION_STATE) o cambió mientras se procesaba (CONCURRENT_UPDATE)")
    @ApiResponse(responseCode = "503", description = "No se pudo enviar el teléfono a la cátedra (CATEDRA_UNAVAILABLE)")
    @PostMapping("/reservations/{reservationProcessId}/phone")



    @ResponseStatus(HttpStatus.ACCEPTED)
    public ReservationResponse submitPhone(@AuthenticationPrincipal Jwt jwt, @PathVariable String reservationProcessId,
                                           @Valid @RequestBody SubmitPhoneRequest request) {
        return mapper.toResponse(reservationService.submitPhone(
                mapper.toCommand(userId(jwt), reservationProcessId, request)));
    }

    // El id sale del claim uid que emite este mismo servicio (ADR-0003). Sin él el token no sirve para reservar.
    private static long userId(Jwt jwt) {
        if (jwt.getClaim("uid") instanceof Number uid) {
            return uid.longValue();
        }
        throw new InsufficientAuthenticationException("El token no trae el identificador del usuario");
    }


    @Operation(summary = "Lista las reservas del usuario",
            description = "Devuelve solo las reservas del usuario autenticado, de la más reciente a la más antigua, con los datos "
                    + "que registra la cátedra. Un turno que todavía está retenido sin confirmar o que ya venció no aparece: "
                    + "la cátedra no lo registra como reserva. No incluye el teléfono del paciente. Todos los parámetros son opcionales.")
    @ApiResponse(responseCode = "200", description = "Página de reservas; la lista puede estar vacía")
    @ApiResponse(responseCode = "400", description = "Parámetro inválido (VALIDATION_ERROR)")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "502", description = "Error de integración con la cátedra (CATEDRA_ERROR)")
    @ApiResponse(responseCode = "503", description = "La cátedra no está disponible (CATEDRA_UNAVAILABLE)")
    @GetMapping("/reservations")


    public ReservationPageResponse list(@AuthenticationPrincipal Jwt jwt, @Valid @ParameterObject ReservationListRequest request) {
        return mapper.toResponse(reservationService.listMyReservations(mapper.toQuery(userId(jwt), request)));
    }


    @Operation(summary = "Cancela una reserva confirmada",
            description = "Cancela una reserva propia que está confirmada. El cuerpo y el motivo son opcionales. Es idempotente: "
                    + "si ya estaba cancelada, responde igual. Solo se pueden cancelar las reservas confirmadas. No se "
                    + "reintenta solo: ante un 503 el usuario repite.")
    @ApiResponse(responseCode = "200", description = "Reserva cancelada (o ya lo estaba); el proceso queda en CANCELLED")
    @ApiResponse(responseCode = "400", description = "Datos inválidos (VALIDATION_ERROR, MALFORMED_REQUEST)")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido o vencido (UNAUTHENTICATED)")
    @ApiResponse(responseCode = "404", description = "La reserva no existe o no es del usuario (RESERVATION_NOT_FOUND)")
    @ApiResponse(responseCode = "409", description = "La reserva no está confirmada (INVALID_RESERVATION_STATE) o cambió mientras "
            + "se procesaba (CONCURRENT_UPDATE)")
    @ApiResponse(responseCode = "502", description = "Error de integración con la cátedra (CATEDRA_ERROR)")
    @ApiResponse(responseCode = "503", description = "La cátedra no está disponible (CATEDRA_UNAVAILABLE)")
    @PostMapping("/reservations/{reservationProcessId}/cancel")



    public CancelReservationResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String reservationProcessId,
                                            @Valid @RequestBody(required = false) CancelReservationRequest request) {
        return mapper.toCancelResponse(reservationService.cancelReservation(
                mapper.toCommand(userId(jwt), reservationProcessId, request)));
    }
}
