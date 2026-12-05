# 0014. Epoch en milisegundos en el protocolo

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Los instantes del protocolo (`startedAtMs`, `endsAtMs`, `serverTimeMs`, `removalAtMs`) se usan en cálculos de reloj que se ejecutan varias veces por segundo en el cliente.

## Decisión
Todas las marcas de tiempo del protocolo son enteros con **epoch en milisegundos (UTC)**, con el sufijo `Ms`. Las duraciones también van en milisegundos.

## Alternativas consideradas
- **ISO-8601**: legible para humanos, pero obliga a parsear en el camino caliente y abre ambigüedades de formato y de zona horaria.

## Consecuencias
- Aritmética directa (`endsAtMs − now`).
- Los valores caben sin pérdida en un `number` de JavaScript (hasta 2⁵³).
- Menos legible en logs y fixtures; las herramientas de debugging pueden mostrar la conversión.
