# 0013. Estado del frontend: reducer puro + Zustand

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El estado de la sala en el cliente se construye a partir de un snapshot y de eventos push versionados. La cuenta regresiva se re-renderiza varias veces por segundo, lo que exige no re-renderizar todo el árbol.

## Decisión
- `roomReducer(state, event)`: función pura que aplica snapshots y eventos (con la regla de versiones del ADR 0008).
- Un store de **Zustand** envuelve el reducer; los componentes se suscriben con selectores.
- La cuenta regresiva vive en un hook (`useCountdown`) fuera del store: deriva de `endsAtMs` y del offset, sin escribir en el store en cada frame.

## Alternativas consideradas
- **Redux Toolkit**: más ceremonia para el mismo patrón.
- **TanStack Query**: pensado para request/response y caché de servidor, no para streams push.
- **Context + useReducer**: re-renderiza todos los consumidores en cada cambio.

## Consecuencias
- El reducer se testea con los fixtures de `packages/protocol/examples`.
- Selectores finos: solo se re-renderiza lo que cambia.
- Zustand es una dependencia pequeña, fácil de reemplazar.
