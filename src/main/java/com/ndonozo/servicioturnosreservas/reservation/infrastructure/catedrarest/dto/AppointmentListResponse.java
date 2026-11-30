package com.ndonozo.servicioturnosreservas.reservation.infrastructure.catedrarest.dto;

import java.util.List;

public record AppointmentListResponse(
        List<AppointmentResponse> appointments,
        long totalCount
) {
}
