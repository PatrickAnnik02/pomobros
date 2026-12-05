# 0007. Arquitectura hexagonal liviana con dominio sin Spring

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
La lógica valiosa (máquina de estados, Dominó, presencia, expulsión) debe ser fácil de testear y no depender del framework. Las salas viven en memoria, pero el diseño debe permitir pasar a persistencia sin reescribir reglas.

## Decisión
Paquetes por feature (`room/`) con tres capas:
- `domain`: Java puro (records, tipos sellados), sin Spring, Jackson ni I/O.
- `application`: casos de uso (`RoomService`) y puertos (`RoomRepository`, `DeadlineScheduler`, `RoomEventPublisher`, `TokenIssuer`).
- `infrastructure`: adaptadores (REST, STOMP, repositorio en memoria, scheduler sobre `TaskScheduler`).

ArchUnit hace cumplir las dependencias permitidas.

## Alternativas consideradas
- **Capas clásicas controller/service/repository con entidades JPA**: modela el dominio alrededor de una base de datos que todavía no existe y mezcla anotaciones de persistencia con reglas.
- **Hexagonal estricta con módulos Maven separados desde el inicio**: demasiada ceremonia para el tamaño actual; los límites de paquetes con ArchUnit dan la misma garantía y se pueden extraer a módulos después.

## Consecuencias
- Tests de dominio en milisegundos, sin contexto de Spring.
- La persistencia futura es un adaptador nuevo de `RoomRepository`.
- Hay que mapear entre el dominio y los DTOs del protocolo (costo aceptado; también aísla el contrato del modelo interno).
