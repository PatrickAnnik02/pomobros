# 0003. Simple broker en memoria e instancia única

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Las salas del MVP viven en memoria, sin base de datos. El objetivo de carga del MVP (200 salas × 8 participantes) entra holgado en una instancia. Operar infraestructura adicional (un broker de mensajería, Redis) tiene costo y complejidad para un proyecto que recién empieza.

## Decisión
Usar el simple broker en memoria de Spring y desplegar **una sola instancia** del servidor.

## Alternativas consideradas
- **Broker relay (RabbitMQ con plugin STOMP) desde el día uno**: habilita varias instancias, pero sin persistencia compartida de las salas no sirve de nada y suma un servicio que operar.
- **Redis pub/sub propio para difundir entre instancias**: reinventa lo que da el broker relay.

## Consecuencias
- Cero infraestructura extra; despliegue simple.
- Un reinicio del servidor pierde todas las salas (aceptado en el MVP; la UI informa "la sala ya no existe").
- Camino de escalado documentado: repositorio de salas en Redis (puerto `RoomRepository`, ADR 0007) + broker relay + afinidad de sala por instancia o un scheduler distribuido para los plazos.
