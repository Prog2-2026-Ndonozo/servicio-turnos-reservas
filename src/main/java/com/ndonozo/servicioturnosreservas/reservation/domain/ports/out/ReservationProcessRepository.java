package com.ndonozo.servicioturnosreservas.reservation.domain.ports.out;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationProcess;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ReservationProcessRepository {
    /** Falla con ReservationConflictException si otro escritor guardó el proceso desde que se leyó. */
    ReservationProcess save(ReservationProcess process);

    /** Sin filtrar por usuario: lo usa quien reacciona a eventos de la cátedra, que no tienen usuario. */
    Optional<ReservationProcess> findByReservationProcessId(String reservationProcessId);

    /** Solo devuelve el proceso si es del usuario: la propiedad por usuario se aplica acá (E §9). */
    Optional<ReservationProcess> findByReservationProcessIdAndUserId(String reservationProcessId, long userId);

    Set<String> findOwnedProcessIds(long userId, Collection<String> reservationProcessIds);

    /** Procesos abiertos (ver {@code ReservationStatus.isOpen}) cuyo vencimiento es anterior a {@code cutoff}, los más viejos primero y hasta {@code limit}. */
    List<ReservationProcess> findOpenExpiredBefore(Instant cutoff, int limit);
}
