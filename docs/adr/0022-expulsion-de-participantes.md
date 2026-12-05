# 0022. Expulsión de participantes por el anfitrión

- **Estado:** Aceptada (reglas (b) y (c) confirmadas en SPEC v0.3)
- **Fecha:** 2026-12-04

## Contexto
Las salas se abren con un link o un código, sin login. Alguien puede entrar a molestar, o puede quedar un participante desconectado ocupando lugar. El anfitrión necesita una herramienta de moderación mínima. Sin cuentas no hay identidad estable para un baneo real, y la expulsión no debe convertirse en una forma de manipular el Efecto Dominó.

## Decisión
- Comando `participant.kick { participantId }`, solo para el anfitrión. No puede expulsarse a sí mismo (`CANNOT_KICK_SELF`). Se permite con el participante conectado o desconectado y en cualquier fase.
- Efectos: el participante pasa a `Left(KICKED)`; su **token se revoca**; sus sesiones reciben `KICKED` y se cierran; su lugar se libera; deja de estar comprometido; sus metas dejan de mostrarse.
- Evento `PARTICIPANT_KICKED { participantId, nickname, byParticipantId }` para todos, y `KICKED` privado para el expulsado.
- **(a) Reingreso con el mismo token**: imposible (el `CONNECT` se rechaza con `KICKED`).
- **(b) Reingreso con el mismo apodo**: el apodo queda bloqueado mientras viva la sala; unirse con él devuelve `409 NICKNAME_TAKEN`, sin revelar la expulsión. Con otro apodo **sí** puede volver, salvo que el anfitrión haya cerrado la sala a nuevas entradas (ADR 0024).
- **(c) Dominó**: la expulsión **no** dispara el Dominó, salvo una **excepción anti-trampa**: si el expulsado es un comprometido de escritorio que estaba desconectado durante su foco (con un abandono pendiente de evaluar), la expulsión resuelve ese abandono en el acto como Dominó (`reason: KICKED_WHILE_PENDING`).

## Alternativas consideradas
- **Sin moderación**: inaceptable en salas abiertas por link.
- **Baneo por IP**: injusto con redes compartidas (NAT, campus, CGNAT) y fácil de evadir.
- **La expulsión siempre dispara el Dominó**: el anfitrión podría romper la racha del grupo a voluntad, y sacar a alguien molesto tendría un castigo colectivo.
- **La expulsión nunca dispara el Dominó**: el anfitrión podría expulsar a quien ya se fue para "salvar" la racha.
- **Interruptor para cerrar la sala a nuevas entradas**: no reemplaza a la expulsión, pero la complementa; se adoptó por separado en el ADR 0024.

## Consecuencias
- Moderación efectiva para el caso común, sin infraestructura de identidad.
- El reingreso con otro apodo sigue siendo posible mientras la sala esté abierta; el anfitrión lo impide cerrándola (ADR 0024).
- Nuevos códigos de error (`CANNOT_KICK_SELF`, `PARTICIPANT_NOT_FOUND`, `KICKED`), un evento y una pantalla en la UI.
- Tests: unitarios de dominio (permisos, efectos, excepción anti-trampa), de integración (sesión cerrada, `CONNECT` rechazado, apodo bloqueado) y E2E (flujo completo del expulsado).
