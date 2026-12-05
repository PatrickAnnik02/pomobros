# 0008. Concurrencia: lock por sala y versión monotónica

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Sobre una misma sala llegan en paralelo comandos de varios clientes, jobs de plazos (fin de fase, gracia, retención, traspaso) y eventos de conexión y desconexión. El estado debe cambiar de forma serializada, y los clientes deben recibir los eventos en orden y detectar si se perdieron alguno.

## Decisión
- Cada sala tiene un `ReentrantLock`. Toda mutación (comando, plazo, presencia) ocurre bajo el lock.
- Cada cambio observable incrementa `version` en 1. Los eventos se publican dentro del lock, en orden de versión.
- En el broker: `setPreservePublishOrder(true)`; en el endpoint: `setPreserveReceiveOrder(true)`.
- El cliente aplica solo `version = known + 1`, descarta las versiones viejas y pide un `state.sync` ante un hueco.

## Alternativas consideradas
- **Actor por sala (executor de un solo hilo)**: correcto y elegante, pero más código e infraestructura para el mismo resultado con este volumen.
- **CAS optimista con reintentos**: complica la publicación ordenada de eventos y los efectos laterales (programar plazos).

## Consecuencias
- Modelo mental simple; no hay condiciones de carrera dentro de una sala.
- Publicar en el simple broker solo encola, así que el lock se retiene poco tiempo.
- La versión da idempotencia y detección de huecos en el cliente.
- Con varias instancias (ADR 0003) haría falta afinidad de sala o un lock distribuido.
