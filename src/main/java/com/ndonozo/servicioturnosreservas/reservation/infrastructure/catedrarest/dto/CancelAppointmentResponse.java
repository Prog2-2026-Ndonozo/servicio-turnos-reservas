package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto;


import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record CancelAppointmentResponse(
        String reservationProcessId,
        String status
) {
}
