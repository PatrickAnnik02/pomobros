# 0015. Imagen única que sirve SPA y API desde el mismo origen

- **Estado:** Aceptada (el proveedor de hosting se decide en la fase 3)
- **Fecha:** 2026-12-04

## Contexto
El frontend es una SPA estática; el backend expone REST y WebSocket. Servirlos desde orígenes distintos obliga a configurar CORS y los orígenes permitidos del WebSocket. El presupuesto de operación es mínimo.

## Decisión
Construir **una sola imagen Docker** (multi-stage: build de la SPA → recursos estáticos de Spring Boot → `mvnw package` → imagen JRE mínima) que sirve la SPA, `/api` y `/ws` desde el **mismo origen**. El **proveedor de hosting queda abierto** y se decide en la fase 3 con un ADR propio (criterios: WebSockets de larga duración, límites del plan gratuito, región, costos).

## Alternativas consideradas
- **SPA en un CDN + API separada**: mejor caché global, pero agrega CORS, orígenes permitidos en el WS y dos despliegues.

## Consecuencias
- Sin CORS ni WebSocket cross-origin; un solo servicio que operar.
- El backend sirve los archivos estáticos (aceptable con este volumen; un CDN delante del mismo origen sigue siendo posible).
- En desarrollo, el proxy de Vite emula el mismo origen.
