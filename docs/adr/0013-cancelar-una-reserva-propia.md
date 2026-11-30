# ADR-0013: Cancelar una reserva propia confirmada (T11)

Fecha: 2026-11-30
Estado: aceptada

## Contexto
E §5.14 pide que el usuario cancele una reserva **propia y confirmada**; E §9 prohíbe tocar las de otro. La cátedra ofrece
`POST /api/appointments/{reservationProcessId}/cancel` (I §12): cuerpo opcional `{"reason"}` de hasta 500 caracteres,
respuesta `200` con `reservationId`, `reservationProcessId`, `status = CANCELLED` y `cancelledAt`. Cancelar una reserva ya
`CANCELLED` es idempotente. Al cancelar publica `AppointmentCancelled` en el topic de acciones (I §15.10). Sus errores
(I §13.1): `404 RESERVATION_NOT_FOUND`, `403 RESERVATION_OWNER_MISMATCH`, `409 RESERVATION_NOT_CANCELLABLE` (estado distinto
de `CONFIRMED` y `CANCELLED`), `400 VALIDATION_ERROR`, `403 STUDENT_INTEGRATION_NOT_FOUND` y `503`.

La cátedra identifica la reserva por `reservationProcessId`, que ya guardamos: no hace falta migración. La máquina de estados
(ADR-0008) ya permite `CONFIRMED → CANCELLED` y ningún otro camino hacia `CANCELLED`. Hoy el listener de Kafka descarta
`AppointmentCancelled`.

## Opciones consideradas

### Orden entre la cátedra y la base local
- **A. Cátedra primero y después guardar `CANCELLED`.** + Nunca decimos «cancelada» antes de que la cátedra lo confirme; si
  se corta entre las dos cosas, repetir el pedido converge porque la cátedra es idempotente. − Hay una ventana corta con la
  cátedra cancelada y nuestra base todavía en `CONFIRMED`.
- **B. Guardar primero y después la cátedra** (como el teléfono). + Sin ventana. − Si la cátedra falla hay que deshacer; si el
  deshacer también falla, la app muestra «cancelada» y la cátedra conserva la reserva: el usuario cree que ya no tiene el
  turno y no se presenta.
- **C. Pedirla y esperar el evento.** + Muy simple. − La respuesta sería «en proceso» y el usuario no sabe cuándo terminó.

### Evento `AppointmentCancelled`
Descartarlo (como hoy) o procesarlo con el mismo caso de uso de resultados que ya maneja confirmación, rechazo, vencimiento e
inválido.

## Decisión
- **Orden: opción A.**
- **Se procesa `AppointmentCancelled`:** un evento más (`AppointmentResultEvent.Cancelled`), una rama en el listener y un caso
  en `HandleAppointmentResultUseCaseImpl`. Pasa a `CANCELLED` solo si la máquina de estados lo permite desde el estado actual
  (hoy, `CONFIRMED`); si ya estaba cancelada o está en otro estado, no hace nada (`NotApplicable`). Se registra el `eventId`
  en la misma transacción, como los demás (ADR-0010). El `reason` del evento no se guarda.
- **Endpoint:** `POST /api/reservations/{reservationProcessId}/cancel`, protegido con el JWT del usuario, con cuerpo opcional
  `{"reason"}` (hasta 500 caracteres; se le quitan los espacios de los extremos y un texto en blanco equivale a no enviarlo).
  Responde `200` con `{reservationProcessId, reservationId, status: "CANCELLED"}`. No incluye `cancelledAt`: no lo guardamos y
  obtenerlo costaría otra consulta a la cátedra; el listado de T10 ya lo trae.
- **Errores, reutilizando los códigos existentes:**

  | Caso | Respuesta |
  |---|---|
  | Proceso inexistente o de otro usuario | `404 RESERVATION_NOT_FOUND` |
  | Estado local distinto de `CONFIRMED` y `CANCELLED` | `409 INVALID_RESERVATION_STATE` |
  | La cátedra responde `RESERVATION_NOT_CANCELLABLE` | `409 INVALID_RESERVATION_STATE` |
  | La cátedra responde `RESERVATION_NOT_FOUND` u `RESERVATION_OWNER_MISMATCH` | `502 CATEDRA_ERROR` (inconsistencia entre sistemas; queda en el log) |
  | La cátedra no responde o responde `5xx` | `503 CATEDRA_UNAVAILABLE` |
  | `reason` de más de 500 caracteres | `400 VALIDATION_ERROR` |

- **Idempotencia y reintentos:**
  - Si localmente ya está `CANCELLED`: `200` sin llamar a la cátedra.
  - Si localmente está `CONFIRMED` y la cátedra ya la tenía cancelada: se guarda `CANCELLED` y se responde `200`.
  - **Un solo intento** hacia la cátedra, sin reintentos automáticos: tras un timeout el usuario repite y es seguro porque la
    cátedra cancela de forma idempotente.
  - Si al guardar hay un choque de versión (el evento de Kafka llegó primero), se relee y, si ya quedó `CANCELLED`, se responde
    igual; si no, el choque se propaga como `409 CONCURRENT_UPDATE` (como en ADR-0010).
- **Propiedad:** igual que confirmar y enviar el teléfono, con `findByReservationProcessIdAndUserId`; un proceso ajeno se
  trata como inexistente.
- **Código (todo en `reservation`):** caso de uso `CancelReservationUseCase` (comando y resultado sellado con `Cancelled`,
  `NotFound` e `InvalidState`); puerto de salida `AppointmentCancellationPort` con su resultado (`Cancelled`, `NotCancellable`)
  y su adaptador y método en el cliente HTTP de `catedrarest`; un método más en `ReservationService`; un `POST` más en
  `ReservationController`; y el evento nuevo en el listener y en el caso de uso de resultados. Sin migración.

## Justificación
La opción A evita el peor error posible, una reserva viva en la cátedra que la app muestra como cancelada; la ventana que deja
la cierra el evento de Kafka y, si falla el guardado, repetir el pedido. Procesar el evento hace que nuestra base converja
también cuando la cancelación vino de otro lado (el panel de la cátedra, otra herramienta con la misma cuenta técnica); sin
él, ese estado desactualizado solo lo corregiría la reconciliación de T12.

## Consecuencias
- **Supuesto:** el contrato no fija ningún plazo para cancelar (por ejemplo, un turno ya pasado). No se inventa una regla
  propia: decide la cátedra. Lo que haga con un turno pasado se verá en la prueba manual.
- **Limitación:** la ventana de la opción A (cátedra cancelada, base todavía `CONFIRMED`) dura hasta que llegue el evento o el
  usuario repita; el listado de T10 puede mostrar `CANCELLED` (dato de la cátedra) antes de que lo muestre `reservation_process`.
- **Limitación:** el motivo (`reason`) solo viaja a la cátedra; no se guarda localmente.
- **Sin verificar contra la cátedra real** al escribir este ADR: el cuerpo exacto que acepta (se envía `{}` sin motivo), el
  formato del evento `AppointmentCancelled` y su comportamiento ante un turno ya pasado. Se verifican en la prueba manual.

## Verificación manual (2026-11-30)
Probado a mano con la cátedra real: `POST /api/reservations/{reservationProcessId}/cancel` sin cuerpo sobre una reserva
`CONFIRMED` del profesional 203 con turno del 27/11 (ya pasado). Respondió `200` y `reservation_process` quedó en `CANCELLED`.
Repetir el pedido respondió `200` y no modificó la fila (idempotencia local, sin llamar a la cátedra). El listado de T10 mostró
la reserva `CANCELLED` con `cancelledAt` de la cátedra.

Un segundo después llegó `AppointmentCancelled` y el listener lo registró «sin efecto» porque el pedido REST ya había dejado
el proceso en `CANCELLED`: es la ventana de la opción A cerrándose sola. Quedan resueltos los tres supuestos: la cátedra
acepta el cuerpo `{}` sin motivo, el nombre del evento es `AppointmentCancelled` y no rechaza cancelar un turno pasado.

No se probó contra la cátedra: el caso en que el evento hace pasar `CONFIRMED` a `CANCELLED` (cancelación hecha fuera de este
servicio), ni un `reason` enviado; ambos se cubren con las pruebas con la cátedra simulada y el listener.
