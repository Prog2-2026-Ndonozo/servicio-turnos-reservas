# ADR-0014: Cerrar los procesos vencidos y reconciliar con la cátedra (T12)

Fecha: 2026-11-30
Estado: aceptada

## Contexto
E §8 pide un comportamiento correcto ante el vencimiento de un hold o de un proceso pendiente, el reinicio con operaciones
pendientes y la pérdida de mensajes, sin ciclos de reintento ilimitados ni «estados locales imposibles de recuperar». I §18.3
dice que un proceso vencido se cierra y que un evento tardío no lo reabre; I §18.4 dice que antes de repetir una acción con
efectos hay que reconciliar con la cátedra usando los identificadores persistidos, y que los reintentos deben ser limitados y
observables.

Ya está resuelto: los mensajes duplicados (`processed_event`, ADR-0010), los timeouts hacia la cátedra y el catálogo (2 s y
5 s), los 503 cuando el catálogo no responde antes de crear un hold (ADR-0007) y los reintentos del listener (5 intentos con
backoff de 1 s a 10 s; luego el evento se descarta con un log `ERROR`).

Quedan dos huecos:
1. El vencimiento es solo perezoso (cuando el usuario vuelve a operar o llega `AppointmentProcessExpired`): un proceso `HELD`,
   `WAITING_FOR_PHONE` o `PHONE_SUBMITTED` cuyo usuario no vuelve queda abierto para siempre.
2. Un evento descartado tras los reintentos (o perdido) deja un proceso `PHONE_SUBMITTED` sin enterarse de su resultado.

## Opciones consideradas

### Cómo se cierra un proceso vencido
- **A. Solo por reloj** (`expiresAt` pasado → `EXPIRED`). + Simple. − Si la cátedra confirmó y el evento se perdió, quedaría
  `EXPIRED` localmente una reserva que existe: el peor estado posible.
- **B. Reconciliar con la cátedra antes de decidir.** + Nunca contradice a la cátedra. − Una consulta más por usuario y ciclo.
- **C. Dejarlo perezoso.** + Sin código nuevo. − No cumple E §8.

### Cuándo corre
Solo al arrancar; solo periódico; o ambos con el mismo trabajo.

### Reintentos observables
Registrar en el log (sin tecnología nueva) o sumar Actuator y Micrometer (no están en el `pom.xml`).

## Decisión
- **Cierre: opción B.** Un barrido toma los procesos abiertos (`HELD`, `WAITING_FOR_PHONE`, `PHONE_SUBMITTED`; el modelo lo expresa con `ReservationStatus.isOpen`, y `CONFIRMED` no cuenta aunque pueda cancelarse) con
  `expiresAt` anterior a *ahora − 1 minuto* (la gracia deja que llegue primero el evento real de la cátedra), los más viejos
  primero y hasta 100 por ciclo. Por cada usuario con procesos así consulta `GET /api/appointments?externalPatientId=user-<id>`
  (la consulta de T10, todas las páginas, con un tope) y busca cada `reservationProcessId` entre lo que la cátedra devuelve
  de ese paciente:

  | La cátedra informa | El proceso local pasa a |
  |---|---|
  | No aparece, o `PHONE_PENDING` | `EXPIRED` |
  | `CONFIRMED`, y el proceso está en `PHONE_SUBMITTED` | `CONFIRMED`, con su `reservationId` |
  | `FAILED` o `CANCELLED` | `FAILED` |
  | `CONFIRMED` y el proceso está en otro estado | no cambia (incoherencia; queda en el log) |

  Si no se pudo leer toda la lista del usuario, «no aparece» no se interpreta: el proceso queda para el próximo ciclo. Si la
  cátedra no responde (`503`), el ciclo se corta y se reintenta en el siguiente; si responde con un error de integración, se
  salta a ese usuario. Cada proceso se guarda por separado, con el bloqueo optimista (`version`): si un evento lo cambió en
  el medio, se deja como está. Un estado final nunca se toca.
- **Cuándo: ambos.** El mismo trabajo corre al arrancar el servicio (cubre el reinicio con operaciones pendientes) y cada 5
  minutos (`app.reconciliation.interval`, por defecto `PT5M`). Un solo trabajo a la vez por instancia; con varias instancias,
  el bloqueo optimista evita que se pisen. Se puede apagar con `app.reconciliation.enabled=false` (lo usan los tests).
- **Reintentos observables, sin tecnología nueva:** no hay reintento inmediato: el ciclo siguiente reintenta, y queda acotado
  porque un proceso que llegó a un estado final no se vuelve a revisar. Cada ciclo con procesos revisados deja un `INFO`
  (revisados, vencidos, confirmados, fallidos, sin resolver) y cada discrepancia con la cátedra deja un `WARN`.
- **Código (todo en `reservation`):** caso de uso `ReconcileExpiredProcessesUseCase` y su resultado
  `ReconciliationSummary`; un método más en `ReservationStatus` (`isOpen`) y otro en `ReservationProcessRepository` (`findOpenExpiredBefore`); reutiliza
  `AppointmentQueryPort`; un disparador `@Scheduled` en `infrastructure/scheduling`; `@EnableScheduling` en `config/`. Sin
  migración.

## Justificación
Consultar antes de vencer evita contradecir a la cátedra con un evento perdido, que es el caso que E §8 pide recuperar, y
usa una consulta que ya existe y está probada contra la cátedra real (T10). Un único trabajo que corre al arrancar y cada
tanto cubre a la vez el reinicio, el evento descartado y el usuario que no vuelve. Registrar en el log es suficiente para
observar los reintentos sin cambiar el stack.

## Consecuencias
- **Limitación:** la cátedra no lista holds sin confirmar ni vencidos; para un proceso `HELD` «no aparece» es lo esperado y se
  cierra como `EXPIRED`.
- **Limitación:** un proceso en `PHONE_SUBMITTED` cuyo evento se perdió se entera del resultado recién al vencer (más 1
  minuto de gracia y hasta 5 de ciclo), no antes.
- **Limitación:** el caso «`CONFIRMED` en la cátedra y el proceso no está en `PHONE_SUBMITTED`» no se corrige solo: la máquina
  de estados no permite ese salto. No debería ocurrir; si ocurre, el `WARN` se repite en cada ciclo.
- **Limitación:** `FAILED` o `CANCELLED` en la cátedra sobre un proceso aún abierto se cierra como `FAILED`; es un supuesto
  propio (la máquina de estados no permite `CANCELLED` desde esos estados).
- **Limitación:** con más de 100 procesos vencidos, el resto se cierra en los ciclos siguientes.
- No se agrega Actuator ni métricas; si hiciera falta, se decide aparte.
- **Sin verificar contra la cátedra real** al escribir este ADR: el comportamiento de `GET /api/appointments` para un
  paciente con muchas reservas (páginas siguientes), que ADR-0012 ya dejó sin probar.

## Verificación manual (2026-11-30)
Probado a mano con la cátedra real: se creó un hold con `POST /api/reservations` y no se confirmó. Pasados unos 10 minutos
(el vencimiento del hold más la gracia de 1 minuto y el ciclo del barrido) el proceso quedó en `EXPIRED` en
`reservation_process`.

No se probó contra la cátedra: la recuperación de un proceso `PHONE_SUBMITTED` cuyo evento se perdió (la cátedra confirmada
y el proceso sin enterarse), porque no se puede provocar a mano; se cubre con las pruebas con la cátedra simulada. Tampoco
se probó la lectura de varias páginas de reservas de un mismo paciente.
