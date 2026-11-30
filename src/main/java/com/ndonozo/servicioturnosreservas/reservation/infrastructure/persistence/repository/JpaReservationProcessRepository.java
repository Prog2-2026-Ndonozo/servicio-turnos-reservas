package com.ndonozo.servicioturnosreservas.reservation.infrastructure.persistence.repository;

import com.ndonozo.servicioturnosreservas.reservation.infrastructure.persistence.entity.ReservationProcessEntity;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatus;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface JpaReservationProcessRepository extends JpaRepository<ReservationProcessEntity, Long> {

    Optional<ReservationProcessEntity> findByReservationProcessId(String reservationProcessId);

    Optional<ReservationProcessEntity> findByReservationProcessIdAndUserId(String reservationProcessId, Long userId);

    @Query("select p.reservationProcessId from ReservationProcessEntity p "
            + "where p.userId = :userId and p.reservationProcessId in :reservationProcessIds")
    Set<String> findOwnedProcessIds(@Param("userId") Long userId,
                                    @Param("reservationProcessIds") Collection<String> reservationProcessIds);

    List<ReservationProcessEntity> findByStatusInAndExpiresAtBeforeOrderByExpiresAtAsc(
            Collection<ReservationStatus> statuses, Instant cutoff, Limit limit);
}
