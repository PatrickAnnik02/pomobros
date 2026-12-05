# 0011. pnpm workspaces y Makefile en la raíz

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El monorepo combina un backend Maven (`apps/server`) con paquetes JavaScript (`apps/web`, `packages/protocol`). Hace falta un punto de entrada único para desarrollar, testear y construir, sin forzar a una herramienta a gestionar el ecosistema de la otra.

## Decisión
- **pnpm workspaces** solo para el lado JS (`apps/web`, `packages/protocol`).
- Un **Makefile** en la raíz como orquestador: `make dev`, `make test`, `make e2e`, `make build`, `make protocol`. Invoca `apps/server/mvnw` y `pnpm`.

## Alternativas consideradas
- **Nx o Turborepo**: valor real con muchos paquetes y caché distribuida; sobredimensionados para tres proyectos.
- **npm workspaces**: más lento y permisivo con las dependencias fantasma.
- **Scripts de `package.json` que llaman a Maven**: acopla el build Java a Node.

## Consecuencias
- Cada ecosistema usa su herramienta nativa; el Makefile es fino y legible.
- `make` está disponible en Linux y macOS; en Windows hace falta WSL o Git Bash (aceptado).
- Si el monorepo crece mucho, se puede migrar a Nx o Turborepo sin cambiar la estructura de carpetas.
