# 0017. Anfitrión único con traspaso automático

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
En el modo sincrónico alguien debe poder iniciar, pausar, saltar y detener el reloj compartido, y ahora también expulsar participantes. Si cualquiera pudiera hacerlo, un participante podría sabotear la sesión. La sala no puede quedar sin control si el anfitrión desaparece.

## Decisión
- Quien crea la sala es el **anfitrión** y el único que controla el reloj, la configuración, la expulsión y el cierre de la sala.
- **Traspaso automático** al participante `Connected` con `joinedAt` más antiguo:
  - de inmediato, si el anfitrión sale explícitamente;
  - a los **60 s** de desconexión, **sea cual sea su tipo de cliente** (el control no puede quedar bloqueado en un teléfono con la pantalla apagada).
- Si el anfitrión vuelve después del traspaso, vuelve como miembro: **el rol queda en quien lo recibió** (confirmado en SPEC v0.3). No hay devolución automática.
- El anfitrión nuevo hereda todos los permisos, incluido el cierre de la sala a nuevas entradas (ADR 0024).
- Si no hay nadie conectado, el rol queda en suspenso hasta que alguien se conecte.

## Alternativas consideradas
- **Cualquiera controla el reloj**: simple, pero expuesto a sabotaje.
- **Reloj automático sin controles**: fiel al espíritu estricto, pero sin flexibilidad para salas informales.
- **El anfitrión recupera el rol al volver**: descartada. Generaría traspasos de ida y vuelta (por ejemplo, con un teléfono que se bloquea y desbloquea) y le quitaría el control a quien lo estaba ejerciendo.
- **Esperar más en móvil antes del traspaso**: descartada; la sala quedaría sin control mientras el teléfono está bloqueado.

## Consecuencias
- Reglas de autorización simples (`NOT_HOST`).
- Un anfitrión móvil que bloquea la pantalla más de 60 s pierde el rol (costo aceptado para garantizar el control de la sala).
- El traspaso es un plazo más del `DeadlineScheduler`.
