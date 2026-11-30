# ADR-0012: Consultar las reservas propias (T10)

Fecha: 2026-11-30
Estado: aceptada

## Contexto
E §5.13 pide que cada usuario consulte **sus propias** reservas y E §9 prohíbe ver las de otro. La cátedra ofrece
`GET /api/appointments` (I §11), que devuelve las reservas de **toda la cuenta técnica** y admite los filtros `status`,
`from`, `to`, `externalPatientId` (coincidencia exacta), `page`, `size` y `sort`; responde con `X-Total-Count` y `Link`, en
orden de fecha y hora descendentes. I §11 aclara que el backend del alumno debe aplicar su propia asociación con el usuario
final y no exponer reservas ajenas.

Ya enviamos `externalPatientId = user-<id>` en cada hold (ADR-0008), así que la cátedra puede filtrar por usuario. Cada
elemento de la lista trae `reservationProcessId`, la misma clave que guarda `reservation_process`. La cátedra crea la reserva
(`PHONE_PENDING`) al confirmar el hold (I §10), por eso los estados de la lista son `PHONE_PENDING`, `CONFIRMED`, `CANCELLED`
y `FAILED`: no incluye holds sin confirmar ni, según el contrato, vencidos.

**Riesgo del filtro solo por `externalPatientId`:** el identificador es el `id` numérico del usuario. Si la base de turnos se
recrea (por ejemplo `docker compose down -v` antes de una demostración), los `id` vuelven a empezar y un usuario nuevo
`user-1` coincidiría con las reservas que la cátedra conserva de otro usuario `user-1` anterior.

## Opciones consideradas

### Fuente de la lista
1. **Solo la base local** (`reservation_process` por `user_id`). + Rápida, sin depender de la cátedra, aislada por
   construcción. − Sin nombre del profesional ni hora de fin; no refleja lo que la cátedra tiene registrado.
2. **La cátedra, filtrada por `externalPatientId`.** + Dato autoritativo y completo con una sola llamada; usa el filtro
   pensado para esto. − Depende de la cátedra y, por sí sola, es vulnerable a la reutilización de `id` descrita arriba.
3. **La cátedra, filtrada por `externalPatientId`, más un cruce con la base local.** + Igual que la 2, pero la propiedad la
   decide también nuestra base: se descarta lo que no sea del usuario. − Una consulta más a la base por pedido.
4. **Híbrida completa** (la base lista y la cátedra aporta el detalle de cada elemento). + Máxima robustez. − La cátedra no
   documenta una consulta por identificador: sería una llamada por elemento o recorrer todo; fuera de alcance.

### Forma de la respuesta
Una lista simple con `X-Total-Count` en el header, o un objeto con los elementos y los datos de paginación. Con el objeto,
la app KMP no depende de leer headers.

## Decisión
- **Fuente: opción 3.**
- **Endpoint:** `GET /api/reservations`, protegido con el JWT del usuario. Parámetros opcionales `status`
  (`PHONE_PENDING`, `CONFIRMED`, `CANCELLED`, `FAILED`; otro valor responde `400 VALIDATION_ERROR`), `page` (por defecto 0) y
  `size` (por defecto 20; de 1 a 100, supuesto propio porque la cátedra no documenta un máximo). Sin `from`, `to` ni `sort`:
  se usa el orden de la cátedra.
- **Pedido a la cátedra:** `GET /api/appointments?externalPatientId=user-<id>&status&page&size`.
- **Doble verificación de la propiedad:** de lo que devuelve la cátedra se descarta (1) lo que no tenga
  `externalPatientId = user-<id>` y (2) lo cuyo `reservationProcessId` no exista en `reservation_process` con el `user_id` del
  usuario. Cada descarte deja un `WARN` con la cantidad, sin datos personales.
- **Respuesta `200`:** `{ items, page, size, totalElements }`. Cada elemento: `reservationId`, `reservationProcessId`,
  `appointmentDate`, `startTime`, `endTime`, `professionalId`, `professionalFirstName`, `professionalLastName`, `status`,
  `createdAt`, `confirmedAt` y `cancelledAt`. **No se expone** `patientPhone` (ni los datos del paciente): no hacen falta para
  mostrar la reserva. `totalElements` sale de `X-Total-Count`. Los estados son los de la cátedra, sin traducir.
- **Errores:** los existentes, `503 CATEDRA_UNAVAILABLE` y `502 CATEDRA_ERROR` (falla hacia un sistema externo: excepciones,
  como en ADR-0007). El caso de uso no tiene desenlaces de negocio propios, así que devuelve la página directamente.
- **Código (todo en `reservation`):** caso de uso `ListMyReservationsUseCase`; puerto de salida `AppointmentQueryPort` con su
  adaptador y cliente HTTP nuevos en `catedrarest`; un método más en `ReservationProcessRepository` para el cruce; un método
  `GET` más en `ReservationController`.

## Justificación
El filtro de la cátedra da el detalle completo sin guardar copia, pero la identidad `user-<id>` puede repetirse si se recrea la
base; el cruce con `reservation_process` cierra ese hueco con una sola consulta por pedido y convierte la propiedad en una
decisión de este servicio, como pide I §11. Reutilizar `reservationProcessId` evita inventar una clave nueva.

## Consecuencias
- **Limitación:** de la cátedra real solo se verificó la consulta sin filtro de estado, con la página 0 y el tamaño por
  defecto (ver abajo). Quedan sin probar contra ella `status`, `size=100` y las páginas siguientes. Si no respetara el filtro
  `externalPatientId`, el cruce local sigue evitando la fuga, pero `totalElements` sería de otras cuentas.
- **Limitación:** `totalElements` es el de la cátedra, también cuando se descartó algún elemento (en el uso normal coincide).
- **Limitación:** un proceso todavía en `HELD`, o ya `EXPIRED`, no aparece: la cátedra no lo lista como reserva.
- **Limitación:** si la cátedra no responde, la consulta falla (`503`): no hay copia local de respaldo.
- El tamaño máximo (100) es un supuesto propio, confirmable con la cátedra.
- Para T11: la cancelación de la cátedra se identifica con `reservationProcessId` (`POST /api/appointments/{reservationProcessId}/cancel`,
  I §12), no con `reservationId`; la propiedad se comprueba con el mismo cruce local.

## Verificación manual (2026-11-30)
Probado a mano con la cátedra real: `GET /api/reservations` sin parámetros, con el token de un usuario que había hecho dos
reservas completas (profesional 203, ambas `CONFIRMED`). La respuesta trajo esas dos, con `reservationId`, hora de inicio y fin,
nombre del profesional y fechas, y `totalElements = 2` (el valor sale del header `X-Total-Count`, así que la cátedra lo envía).
Las dos coinciden con las filas `CONFIRMED` de `reservation_process` y con el `user_id` que las creó. La respuesta no trae el
teléfono ni los datos del paciente.

No se probó contra la cátedra: el filtro `status`, `size=100`, las páginas siguientes, ni un usuario sin reservas. El aislamiento
entre usuarios y el cruce con la base se cubren con las pruebas contra PostgreSQL real y la cátedra simulada.
