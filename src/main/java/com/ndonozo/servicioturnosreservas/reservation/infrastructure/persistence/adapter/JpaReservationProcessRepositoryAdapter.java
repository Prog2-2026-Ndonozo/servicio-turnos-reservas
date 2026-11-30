package com.ndonozo.servicioturnosreservas.reservation.infrastructure.persistence.adapter;

import com.ndonozo.servicioturnosreservas.reservation.domain.exception.ReservationConflictException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationProcess;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatus;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.persistence.mapper.ReservationProcessMapper;
import com.ndonozo.servicioturnosreservas.reservation.infrastructure.persistence.repository.JpaReservationProcessRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class JpaReservationProcessRepositoryAdapter implements ReservationProcessRepository {

    private final JpaReservationProcessRepository repository;
    private final ReservationProcessMapper mapper;

    @Override
    public ReservationProcess save(ReservationProcess process) {
        try {
            return mapper.toDomain(repository.saveAndFlush(mapper.toEntity(process)));
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ReservationConflictException("El proceso " + process.reservationProcessId() + " cambió mientras se modificaba", e);
        }
    }

    @Override
    public Optional<ReservationProcess> findByReservationProcessIdAndUserId(String reservationProcessId, long userId) {
        return repository.findByReservationProcessIdAndUserId(reservationProcessId, userId).map(mapper::toDomain);
    }

    @Override
    public Optional<ReservationProcess> findByReservationProcessId(String reservationProcessId) {
        return repository.findByReservationProcessId(reservationProcessId).map(mapper::toDomain);
    }

    @Override
    public Set<String> findOwnedProcessIds(long userId, Collection<String> reservationProcessIds){
        return repository.findOwnedProcessIds(userId, reservationProcessIds);
    }

    @Override
    public List<ReservationProcess> findOpenExpiredBefore(Instant cutoff, int limit) {
        // El modelo decide cuáles estados están abiertos; la base solo filtra.
        Set<ReservationStatus> open = EnumSet.noneOf(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            if (status.isOpen()) {
                open.add(status);
            }
        }
        return repository.findByStatusInAndExpiresAtBeforeOrderByExpiresAtAsc(open, cutoff, Limit.of(limit))
                .stream().map(mapper::toDomain).toList();
    }
}
