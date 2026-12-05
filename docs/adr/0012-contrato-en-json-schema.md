# 0012. Contrato en JSON Schema compartido

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El backend (Java) y el frontend (TypeScript) intercambian decenas de comandos y eventos. Mantener tipos escritos a mano en dos lenguajes conduce a desalineaciones silenciosas.

## Decisión
- `packages/protocol` es la fuente de verdad: **JSON Schema** para el envelope, los comandos, los eventos y la API REST.
- Los tipos TypeScript se **generan** desde los esquemas (`json-schema-to-typescript`) y no se editan a mano; la CI falla si el código generado tiene diferencias.
- El backend usa records Java escritos a mano, y sus tests **validan** cada serialización contra el esquema.
- `packages/protocol/examples/` contiene payloads de ejemplo que sirven como fixtures *golden* en ambos lados.
- Todo en inglés (ADR 0016).

## Alternativas consideradas
- **Tipos escritos a mano en ambos lados**: se desincronizan sin que nada falle.
- **Generar las clases Java desde el esquema**: código generado poco idiomático; se pierden los records y los tipos sellados.
- **AsyncAPI como fuente**: excelente para documentar canales; se agrega en la fase 3 referenciando los mismos esquemas, pero no como fuente.

## Consecuencias
- Un cambio de contrato rompe los builds de los dos lados hasta que se alinean.
- Los fixtures compartidos documentan el protocolo con ejemplos reales.
- Hay que aprender JSON Schema y mantener el pipeline de generación.
