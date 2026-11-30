package com.ndonozo.servicioturnosreservas.reservation.application.usecases;

import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraIntegrationException;
import com.ndonozo.servicioturnosreservas.reservation.application.exception.CatedraUnavailableException;
import com.ndonozo.servicioturnosreservas.reservation.domain.exception.ReservationConflictException;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.Appointment;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.AppointmentPage;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ExternalPatientId;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReconciliationSummary;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationProcess;
import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReservationStatus;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.ReconcileExpiredProcessesUseCase;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.AppointmentQueryPort;
import com.ndonozo.servicioturnosreservas.reservation.domain.ports.out.ReservationProcessRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Cierra los procesos que siguen abiertos después de su vencimiento (E §8, I §18.3 y §18.4; ADR-0014).
 * <p>
 * Antes de decidir le pregunta a la cátedra, porque un evento perdido pudo dejar sin enterarse a un proceso que ella ya
 * confirmó. Un solo intento por ciclo: si la cátedra no responde, el ciclo siguiente reintenta. No abre una transacción
 * propia: cada proceso se guarda por separado y con bloqueo optimista, así un evento que lo cambió en el medio gana.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReconcileExpiredProcessesUseCaseImpl implements ReconcileExpiredProcessesUseCase {

    /** Espera extra después de expiresAt para que llegue primero el evento real de la cátedra. */
    static final Duration GRACE = Duration.ofMinutes(1);
    /** Tope de procesos por ciclo: el resto se cierra en los ciclos siguientes. */
    static final int BATCH = 100;
    static final int PAGE_SIZE = 100;
    /** Tope de páginas por usuario: si no alcanzan, «no aparece» no se interpreta y el proceso espera al próximo ciclo. */
    static final int MAX_PAGES = 10;

    private final ReservationProcessRepository repository;
    private final AppointmentQueryPort appointments;
    private final Clock clock;

    @Override
    public ReconciliationSummary reconcile() {
        Instant now = Instant.now(clock);
        List<ReservationProcess> open = repository.findOpenExpiredBefore(now.minus(GRACE), BATCH);
        Tally tally = new Tally();
        Map<Long, List<ReservationProcess>> byUser = open.stream()
                .collect(Collectors.groupingBy(ReservationProcess::userId, LinkedHashMap::new, Collectors.toList()));

        boolean catedraDown = false;
        for (Map.Entry<Long, List<ReservationProcess>> entry : byUser.entrySet()) {
            List<ReservationProcess> processes = entry.getValue();
            if (catedraDown) {
                tally.unresolved += processes.size();
                continue;
            }
            CatedraView view;
            try {
                view = read(entry.getKey());
            } catch (CatedraUnavailableException e) {
                // Si no responde para uno, no responde para los demás: se corta el ciclo y se reintenta en el siguiente.
                log.warn("La cátedra no responde: los procesos vencidos se revisan en el próximo ciclo ({})", e.getMessage());
                catedraDown = true;
                tally.unresolved += processes.size();
                continue;
            } catch (CatedraIntegrationException e) {
                log.warn("No se pudieron leer las reservas del usuario {} en la cátedra: {}", entry.getKey(), e.getMessage());
                tally.unresolved += processes.size();
                continue;
            }
            processes.forEach(process -> close(process, view, now, tally));
        }

        ReconciliationSummary summary = new ReconciliationSummary(open.size(), tally.expired, tally.confirmed,
                tally.failed, tally.unresolved);
        if (open.isEmpty()) {
            log.debug("Barrido de procesos vencidos: nada para revisar");
        } else {
            log.info("Barrido de procesos vencidos: revisados={}, vencidos={}, confirmados={}, fallidos={}, sin resolver={}",
                    summary.reviewed(), summary.expired(), summary.confirmed(), summary.failed(), summary.unresolved());
        }
        return summary;
    }

    /** Lo que la cátedra tiene de ese paciente; {@code complete} dice si se leyó la lista entera. */
    private CatedraView read(long userId) {
        String patient = ExternalPatientId.of(userId);
        Map<String, Appointment> byProcessId = new HashMap<>();
        long fetched = 0;
        for (int page = 0; page < MAX_PAGES; page++) {
            AppointmentPage result = appointments.findByPatient(patient, null, page, PAGE_SIZE);
            fetched += result.items().size();
            result.items().stream()
                    .filter(appointment -> patient.equals(appointment.externalPatientId()))
                    .forEach(appointment -> byProcessId.put(appointment.reservationProcessId(), appointment));
            if (result.items().isEmpty() || fetched >= result.totalElements()) {
                return new CatedraView(byProcessId, true);
            }
        }
        return new CatedraView(byProcessId, false);
    }

    private void close(ReservationProcess process, CatedraView view, Instant now, Tally tally) {
        Optional<ReservationProcess> target = decide(process, view, now);
        if (target.isEmpty()) {
            tally.unresolved++;
            return;
        }
        try {
            ReservationProcess saved = repository.save(target.get());
            switch (saved.status()) {
                case CONFIRMED -> tally.confirmed++;
                case FAILED -> tally.failed++;
                default -> tally.expired++;
            }
        } catch (ReservationConflictException e) {
            log.info("El proceso {} cambió mientras se revisaba; se vuelve a revisar en el próximo ciclo",
                    process.reservationProcessId());
            tally.unresolved++;
        }
    }

    private Optional<ReservationProcess> decide(ReservationProcess process, CatedraView view, Instant now) {
        Appointment theirs = view.byProcessId().get(process.reservationProcessId());
        if (theirs == null) {
            // La cátedra no lista holds sin confirmar: para un HELD «no aparece» es lo esperado.
            return view.complete() ? Optional.of(process.transitionTo(ReservationStatus.EXPIRED, now)) : Optional.empty();
        }
        return switch (theirs.status()) {
            case PHONE_PENDING -> Optional.of(process.transitionTo(ReservationStatus.EXPIRED, now));
            case CONFIRMED -> confirmed(process, theirs, now);
            case CANCELLED, FAILED -> {
                log.warn("El proceso {} sigue abierto ({}) pero la cátedra tiene su reserva en {}: se cierra como FAILED",
                        process.reservationProcessId(), process.status(), theirs.status());
                yield Optional.of(process.transitionTo(ReservationStatus.FAILED, now));
            }
        };
    }

    private Optional<ReservationProcess> confirmed(ReservationProcess process, Appointment theirs, Instant now) {
        if (process.status() == ReservationStatus.PHONE_SUBMITTED && theirs.reservationId() != null) {
            log.warn("El proceso {} estaba vencido sin resultado y la cátedra ya lo confirmó: se recupera el evento perdido",
                    process.reservationProcessId());
            return Optional.of(process.confirmedAs(theirs.reservationId(), now));
        }
        // La máquina de estados no permite confirmar desde otro estado: no se fuerza, queda a la vista en el log.
        log.warn("El proceso {} está en {} pero la cátedra lo tiene CONFIRMED: no se puede conciliar",
                process.reservationProcessId(), process.status());
        return Optional.empty();
    }

    private record CatedraView(Map<String, Appointment> byProcessId, boolean complete) {
    }

    private static final class Tally {
        int expired;
        int confirmed;
        int failed;
        int unresolved;
    }
}