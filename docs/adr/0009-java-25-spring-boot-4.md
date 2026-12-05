# 0009. Java 25 + Spring Boot 4 + hilos virtuales

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El backend es Java + Spring Boot por decisión del proyecto (aprendizaje y portfolio). El modelo de dominio se basa en estados cerrados y datos inmutables.

## Decisión
Java 25 (LTS vigente), Spring Boot 4.x (la versión estable al iniciar la fase 1) y hilos virtuales habilitados (`spring.threads.virtual.enabled=true`). Las versiones exactas se fijan en el `pom.xml` al iniciar la fase 1.

## Alternativas consideradas
- **Java 21 (LTS anterior)**: válido, pero sin las mejoras más recientes del lenguaje y la JVM.
- **Kotlin**: excelente ergonomía, pero el objetivo de aprendizaje declarado es Java.

## Consecuencias
- Records, tipos sellados y pattern matching en `switch` encajan con `TimerState`, `Presence` y `RoomMode`.
- Los hilos virtuales simplifican el I/O sin ajustar pools.
- Hay que verificar la compatibilidad de las librerías (jqwik, ArchUnit, PIT, Gatling) con Java 25 al iniciar.
