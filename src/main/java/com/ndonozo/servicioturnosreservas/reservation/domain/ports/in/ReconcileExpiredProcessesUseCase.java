package com.ndonozo.servicioturnosreservas.reservation.domain.ports.in;

import com.ndonozo.servicioturnosreservas.reservation.domain.model.ReconciliationSummary;

public interface ReconcileExpiredProcessesUseCase {
    ReconciliationSummary reconcile();
}
