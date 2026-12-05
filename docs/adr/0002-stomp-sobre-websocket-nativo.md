# 0002. STOMP sobre WebSocket nativo, sin SockJS

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Hace falta comunicación bidireccional en tiempo real: el servidor difunde eventos de sala y los clientes envían comandos. El backend es Spring Boot. Los navegadores objetivo (las dos últimas versiones de los principales, incluidos los móviles) soportan WebSocket de forma nativa.

## Decisión
Usar STOMP 1.2 sobre WebSocket nativo en el endpoint `/ws`, con destinos `/app` (comandos), `/topic` (difusión) y `/user/queue` (mensajes privados). Heartbeats de 10 s/10 s. Cliente `@stomp/stompjs`. Sin SockJS.

## Alternativas consideradas
- **SockJS como fallback**: el long-polling ya no hace falta para los navegadores objetivo, agrega una capa de transporte que complica el debugging y cambia la semántica de las desconexiones.
- **WebSocket crudo con protocolo propio**: más control, pero habría que reimplementar routing por destino, suscripciones, heartbeats y frames de error.
- **SSE + REST para los comandos**: el servidor solo puede empujar en una dirección; dos canales para una misma sesión complican la autorización y el orden.
- **Socket.IO**: sin un servidor Java mantenido de primera clase.

## Consecuencias
- Spring aporta interceptores de canal (auth en el `CONNECT`), `@MessageMapping` y el simple broker sin código propio.
- Los heartbeats de STOMP dan la detección de conexiones muertas que necesita la lógica de presencia (ADR 0019).
- Se depende del framing STOMP: las herramientas de carga deben hablarlo (Gatling lo permite).
- Redes corporativas que bloqueen WebSocket quedan sin soporte (riesgo aceptado).
