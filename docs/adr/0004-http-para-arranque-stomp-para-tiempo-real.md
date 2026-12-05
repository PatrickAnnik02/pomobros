# 0004. HTTP para el arranque, STOMP para el tiempo real

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Crear una sala, consultarla y unirse con un apodo son operaciones request/response con errores de negocio claros (no existe, apodo tomado, sala llena) y necesitan límites por IP. La conexión STOMP necesita una identidad ya emitida para autenticarse en el `CONNECT`.

## Decisión
- HTTP (`/api`) para crear (`POST /api/rooms`), ver la vista previa (`GET /api/rooms/{code}`), unirse (`POST /api/rooms/{code}/participants`) y salir por beacon (`POST /api/rooms/{roomId}/leave`). Los errores usan RFC 9457 Problem Details con un `code` estable.
- STOMP para todo lo demás: comandos de reloj, metas, configuración, expulsión, presencia y difusión de eventos.

## Alternativas consideradas
- **Todo por WebSocket**: obliga a aceptar conexiones anónimas y a modelar errores de negocio en el handshake o en mensajes ad hoc; el rate limiting por IP se vuelve más difícil.

## Consecuencias
- Errores HTTP estándar, fáciles de testear y de limitar.
- El token de reconexión existe antes de abrir el socket, y el `CONNECT` siempre está autenticado.
- `sendBeacon` permite una salida explícita confiable al cerrar la página, algo que un mensaje WS no garantiza.
- Dos superficies de API para documentar, ambas descriptas en `packages/protocol` (ADR 0012).
