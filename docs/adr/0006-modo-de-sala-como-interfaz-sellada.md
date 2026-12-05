# 0006. Modo de sala como interfaz sellada + `PhaseTimer` reutilizable

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El MVP implementa el modo sincrónico, pero el producto prevé otros modos, no necesariamente sincrónicos (cooperativo, biblioteca). El diseño del dominio debe tratar al modo como una variante, sin que sumar uno nuevo obligue a reescribir la sala, la infraestructura ni el contrato.

## Decisión
- `RoomMode` es una **interfaz sellada** (`sealed interface RoomMode permits SynchronousMode, …`): una estrategia que maneja los comandos de tiempo, los plazos y los cambios de presencia, y expone políticas (`GoalPolicy`, `AbandonmentPolicy`, `StreakPolicy`).
- `Room` resuelve lo común (participantes, presencia, anfitrión, expulsión, link externo, metas, racha, versionado) y delega en el modo lo variable.
- `PhaseTimer` es una máquina de estados de fases independiente del modo: el modo sincrónico tiene uno por sala; un modo cooperativo tendría uno por participante.
- El contrato ya lo refleja: `modeState` discriminado por `mode` y `scope` en cada reloj.

## Alternativas consideradas
- **Herencia de `Room`** (`SyncRoom extends Room`): acopla lo común con lo variable y fuerza jerarquías frágiles.
- **Flags e `if/else` por modo**: crece mal y esconde reglas.
- **Plugins cargados dinámicamente**: complejidad innecesaria para un conjunto de modos conocido y pequeño.

## Consecuencias
- Los `switch` sobre el modo son exhaustivos: el compilador señala qué actualizar al sumar uno.
- `PhaseTimer` se testea aislado y se reutiliza.
- Agregar un modo = una clase nueva, sus políticas, sus esquemas y su UI. Se validará con un spike de `CooperativeMode` en la fase 3.
