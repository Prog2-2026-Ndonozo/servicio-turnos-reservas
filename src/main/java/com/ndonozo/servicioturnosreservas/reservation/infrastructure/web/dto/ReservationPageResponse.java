package com.ndonozo.servicioturnosreservas.reservation.infrastructure.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ReservationPageResponse(
        @Schema(description = "Reservas de esta página, de la más reciente a la más antigua")
        List<ReservationItemResponse> items,
        @Schema(description = "Número de página, desde 0", example = "0")
        int page,
        @Schema(description = "Tamaño de página pedido", example = "20")
        int size,
        @Schema(description = "Total de reservas que la cátedra informa para el filtro", example = "3")
        long totalElements
) {
}