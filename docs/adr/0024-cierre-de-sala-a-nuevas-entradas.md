# 0024. Cierre de la sala a nuevas entradas

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Las salas se abren con un link o un código corto, sin cuentas. La expulsión (ADR 0022) revoca el token y bloquea el apodo, pero el expulsado puede volver con otro apodo. Además, un grupo ya armado puede querer que no entre nadie más (por ejemplo, si el link circuló de más). Hace falta una herramienta simple que no requiera identidad persistente.

## Decisión
- El anfitrión puede **cerrar la sala a nuevas entradas** (`room.lock`) y **reabrirla** (`room.unlock`) en cualquier momento y fase. Las salas se crean abiertas.
- Los comandos son idempotentes; cada cambio efectivo emite `ROOM_LOCK_CHANGED { joinsLocked, byParticipantId }`.
- Con la sala cerrada:
  - Unirse con una identidad nueva (`POST /api/rooms/{code}/participants`) devuelve **`423 ROOM_LOCKED`**, antes de validar el apodo y la capacidad.
  - La vista previa informa `joinsLocked: true`, y la UI muestra una pantalla de sala cerrada sin pedir el apodo.
  - Quienes **ya tienen un token válido** pueden volver: tanto los que se reconectan (`Connected`/`Disconnected`) como **todos los retirados no expulsados**, ya sea por salida explícita (`LEFT`), gracia (`DISCONNECT_TIMEOUT`) o retención (`INACTIVE_TIMEOUT`), si hay lugar (confirmado en SPEC v0.3). Vuelven como miembros, con su `participantId` y su apodo.
  - **Solo se bloquean** las identidades nuevas (`423 ROOM_LOCKED`) y los expulsados (token revocado).
  - El bloqueo se aplica únicamente en `POST /api/rooms/{code}/participants`; el `CONNECT` STOMP no consulta `joinsLocked`.
- El estado (`joinsLocked`) es de la sala, persiste a través de los traspasos de anfitrión y figura en el snapshot.
- Para que el reingreso sea siempre posible, **los apodos quedan reservados por su registro mientras viva la sala**, incluidos los de retirados y expulsados. El cliente **conserva el token tras "Salir"** y ofrece "Volver a la sala".

## Alternativas consideradas
- **Contraseña de sala**: suma un secreto que hay que distribuir y recordar, y no impide que alguien que la conoce vuelva con otro apodo.
- **Aprobación de ingreso por el anfitrión** (sala de espera): más control, pero exige un estado intermedio, nuevos eventos y una UI de cola; desproporcionado para el MVP. Queda como evolución posible (`joinsLocked` podría pasar a un `JoinPolicy` con `OPEN`, `LOCKED` y `APPROVAL`).
- **Bloquear también a los retirados con token**: castigaría a quien perdió la conexión por más tiempo que la gracia (por ejemplo, una notebook suspendida); el objetivo es frenar a personas nuevas, no a las que ya estaban. Descartada.
- **Bloquear solo a quienes salieron con "Salir"** (y dejar volver a los retirados por gracia o retención): distingue casos que, para el objetivo del cierre, son equivalentes (personas que ya estaban), e impide corregir un "Salir" tocado por error. Descartada.
- **Cerrar automáticamente al empezar el foco**: impone una regla que no todos los grupos quieren.

## Consecuencias
- Mitigación efectiva del reingreso de un expulsado con otro apodo, y control del tamaño del grupo sin cuentas.
- Un nuevo código de error (`ROOM_LOCKED`, HTTP 423), un evento, dos comandos y un campo en la vista previa y el snapshot.
- Si el anfitrión cierra la sala y se va, el anfitrión nuevo hereda el estado y puede reabrirla.
- Quien sale con "Salir" puede volver incluso con la sala cerrada; para echar a alguien de verdad, el anfitrión debe expulsarlo.
- La reserva de apodos mientras viva la sala hace que un apodo usado por alguien que se fue no vuelva a estar disponible para otra persona (costo menor en salas efímeras de hasta 12 h).
- Tests: unitarios de dominio (permisos, idempotencia, rechazo de identidades nuevas, reingreso con token para cada motivo de retiro no expulsado y rechazo para `KICKED`, reserva de apodos, persistencia tras el traspaso), de integración (`423`, vista previa, difusión del evento, `CONNECT` aceptado o rechazado según el caso) y E2E (cierre y reapertura con un tercer navegador, y "Salir" seguido de "Volver a la sala" con la sala cerrada).
