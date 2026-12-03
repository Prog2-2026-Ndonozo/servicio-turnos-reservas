package com.ndonozo.servicioturnosreservas.reservation.infrastructure.scheduling;

import com.ndonozo.servicioturnosreservas.reservation.domain.ports.in.ReconcileExpiredProcessesUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Dispara el barrido de procesos vencidos al arrancar (reinicio con operaciones pendientes) y cada
 * {@code app.reconciliation.interval} (ADR-0014). Se apaga con {@code app.reconciliation.enabled=false}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.reconciliation.enabled", havingValue = "true", matchIfMissing = true)
public class ExpiredProcessesScheduler {

    private final ReconcileExpiredProcessesUseCase reconcile;

    @EventListener(ApplicationReadyEvent.class)
    public void atStartup() {
        run("arranque");
    }           // Cubrimos los procesos pendientes con el reinicio al arrancar

    @Scheduled(initialDelayString = "${app.reconciliation.interval:PT5M}", fixedDelayString = "${app.reconciliation.interval:PT5M}")
    public void periodically() {
        run("periódico");
    }          // barrido cada 5 minutos

    // Un fallo inesperado no puede frenar los ciclos siguientes.
    private void run(String origin) {
        try {
            reconcile.reconcile();
        } catch (RuntimeException e) {
            log.error("Falló el barrido de procesos vencidos ({}); se reintenta en el próximo ciclo", origin, e);
        }
    }
}
