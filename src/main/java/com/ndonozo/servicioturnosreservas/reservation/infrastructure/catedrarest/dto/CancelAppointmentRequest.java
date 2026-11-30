package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CancelAppointmentRequest(
        String reason
) {
}
