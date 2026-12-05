# 0001. Reloj autoritativo en el servidor con deadlines absolutos

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
En el modo sincrónico todos los participantes deben ver el mismo estado (planificación, foco, recreo) y el mismo tiempo restante. Los relojes de los dispositivos no están sincronizados entre sí. Los navegadores frenan los timers de las pestañas en segundo plano. Además, la racha y el Efecto Dominó dependen de cuándo empieza y termina cada foco, así que hace falta un árbitro confiable.

## Decisión
El servidor es la única fuente de verdad del reloj. En cada transición publica el estado con instantes absolutos en tiempo de servidor (`startedAtMs`, `endsAtMs`). No envía ticks. Cada cliente estima su desfase con el servidor mediante pings tipo NTP (5 muestras; se usa la de menor RTT) y calcula el tiempo restante con un reloj monotónico (`performance.now()`). El servidor programa la transición en `endsAt`, y la fase siguiente empieza exactamente en el `endsAt` de la anterior, así los retrasos de ejecución no se acumulan. El cliente nunca avanza de fase por su cuenta: espera el `PHASE_CHANGED`.

## Alternativas consideradas
- **Ticks del servidor cada segundo**: N mensajes por segundo y por sala, jitter visible, y aun así hace falta compensar la latencia. No escala ni mejora la precisión.
- **Reloj en el cliente del anfitrión**: si el anfitrión se cae, se cae la sala; permite manipular el tiempo; complica el Dominó.
- **Deadlines + ticks de refuerzo**: redundante; los deadlines alcanzan.

## Consecuencias
- Un mensaje por transición: tráfico mínimo e independiente de la duración de las fases.
- Precisión limitada por el error del offset (≤ RTT/2), suficiente para mostrar segundos.
- El servidor necesita un scheduler confiable con guardas y un barrido de seguridad para jobs perdidos. *Aclaración (SPEC v0.3): la guarda es que cada despertar aplica `advanceIfDue(now)` bajo el lock de la sala, que no hace nada si no hay un plazo vencido; no hace falta comparar `phaseSeq` (SPEC §5.2).*
- Tests deterministas: el tiempo se inyecta (`InstantSource`) tanto en el dominio como en la aplicación.
