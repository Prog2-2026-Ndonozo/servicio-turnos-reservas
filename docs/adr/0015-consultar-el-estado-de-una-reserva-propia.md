# ADR-0015: Consultar el estado de una reserva propia (T12.2)

Fecha: 2026-12-03
Estado: aceptada

## Contexto
Cuando la cátedra rechaza el teléfono (`AdditionalInformationRejected`, I §15.7), el proceso pasa de `PHONE_SUBMITTED` a
`WAITING_FOR_PHONE` y guarda el motivo en `rejection_reason` (ADR-0010, ADR-0011). I §15.7 aclara que el proceso sigue
disponible hasta `expiresAt` y que se puede enviar otro teléfono. Pero el usuario no tiene cómo enterarse:

- `GET /api/reservations` (ADR-0012) sale de la cátedra, que no lista procesos sin confirmar, y para ella `PHONE_PENDING` es
  igual antes y después del rechazo.
- Ningún DTO ni endpoint expone `rejection_reason`.
- No hay canal de aviso hacia la app (ni push ni tiempo real).

Si el usuario no reintenta, el turno retenido vence en silencio. Hoy solo se nota de forma indirecta: `POST /phone` responde 202
si el proceso ya volvió a `WAITING_FOR_PHONE` y `409 INVALID_RESERVATION_STATE` si todavía está en `PHONE_SUBMITTED`.

## Opciones consideradas

### Dónde se expone
1. **`GET /api/reservations/{reservationProcessId}`, leyendo solo la base local.** + Es lo único que ve el estado intermedio;
   no depende de la cátedra, así que responde aunque ella esté caída. − Un endpoint más.
2. Agregar el estado al listado. − El listado sale de la cátedra y no incluye procesos sin confirmar.
3. Consultar a la cátedra por proceso. − No hay consulta por identificador documentada; no se inventa contrato.

### Forma de la respuesta
1. **DTO nuevo** con `reservationProcessId`, `status`, `expiresAt`, `rejectionReason` y `reservationId`. + No cambia las
   respuestas de crear, confirmar y enviar el teléfono. 
2. Reutilizar `ReservationResponse` con un campo opcional. − Cambia el contrato de otros tres endpoints.

### Qué motivo se muestra y cuándo
1. **El código tal como lo guarda la cátedra, solo con el proceso en `WAITING_FOR_PHONE`.** + No toca la máquina de estados ni
   el reenvío del teléfono: tras reenviarlo (`PHONE_SUBMITTED`) el motivo viejo no se muestra.
2. Traducir los códigos a una lista propia. − Habría que inventar valores que el contrato no define.
3. Borrar el motivo al reenviar. − Toca `SubmitPhoneUseCaseImpl`, ya probado.

### Procesos vencidos que el barrido aún no cerró
1. **Devolver el estado guardado**; la app compara `expiresAt` con la hora actual. + Igual que el resto de los endpoints.
2. Calcular `EXPIRED` al responder. − Mostraría un estado que la base todavía no tiene.

## Decisión
- **Endpoint:** `GET /api/reservations/{reservationProcessId}`, protegido con el JWT del usuario. Lee `reservation_process` con
  `findByReservationProcessIdAndUserId`; no llama a la cátedra.
- **Respuesta `200`:** `{ reservationProcessId, status, expiresAt, rejectionReason, reservationId }`. `status` es el estado local
  (ADR-0008). `rejectionReason` es el código de la cátedra y solo viene con `status = WAITING_FOR_PHONE` tras un rechazo; en otro
  caso es `null`. `reservationId` solo viene con la reserva confirmada o cancelada. **No se exponen** `holdId`, `patientPhone` ni
  `externalPatientId`.
- **Regla de dominio:** `ReservationProcess.activeRejectionReason()` devuelve el motivo solo si el estado es `WAITING_FOR_PHONE`.
- **Errores:** `404 RESERVATION_NOT_FOUND` si el proceso no existe o es de otro usuario (no se revela que existe, como en
  ADR-0013); `401 UNAUTHENTICATED` sin token válido. No hay `503` de la cátedra porque no se la consulta.
- **Contrato hacia KMP:** tras `POST /phone` (202) la app consulta este endpoint cada pocos segundos, con un tope. Con
  `PHONE_SUBMITTED` sigue esperando; con `WAITING_FOR_PHONE` y `rejectionReason` distinto de `null` pide otro teléfono; con
  `CONFIRMED` termina; con `EXPIRED` o `FAILED` empieza de nuevo. Un `WAITING_FOR_PHONE` sin motivo es la espera normal, antes
  del primer envío.
- **Código (todo en `reservation`):** caso de uso `GetReservationStatusUseCase` (consulta `ReservationStatusQuery`, resultado
  `ReservationStatusResult`); un método más en `ReservationService`, en el mapper y un `GET` más en `ReservationController`; sin
  puertos de salida nuevos.

## Justificación
El dato ya está guardado y es del usuario: lo que faltaba era un camino para leerlo. Leer solo la base local evita depender de
una consulta que la cátedra no ofrece y hace que la app pueda seguir el proceso aunque ella esté caída. Mostrar el motivo solo
en `WAITING_FOR_PHONE` resuelve el motivo viejo sin tocar código ya probado.

## Consecuencias
- Resuelve la limitación de que el usuario no se entera del rechazo; no agrega notificaciones: la app tiene que consultar
  (polling). Push y tiempo real quedan fuera de alcance.
- El estado es el local: si se perdió un evento, puede estar atrasado respecto de la cátedra hasta que el barrido (ADR-0014)
  lo reconcilie. Pasado `expiresAt` un proceso abierto se ve como abierto hasta el próximo ciclo (hasta unos minutos).
- El motivo es un código de la cátedra, abreviado a 100 caracteres al guardarlo; la app decide el texto que muestra. Si la
  cátedra agrega códigos nuevos, la app debe tolerarlos.
- Los procesos `CANCELLED`, `EXPIRED` y `FAILED` también se consultan; no hay límite de antigüedad.
