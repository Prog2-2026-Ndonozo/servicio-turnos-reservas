package com.ndonozo.servicioturnosreservas.reservation.domain.model;

public record ReconciliationSummary(
        int reviewed,
        int expired,
        int confirmed,
        int failed,
        int unresolved
) {
}
