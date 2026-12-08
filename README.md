# Pomobros

Pomodoro social para estudiar en grupo. Se entra a una sala con un link o un código y un apodo, sin cuenta. Todos comparten el mismo reloj, que controla el servidor. Antes de cada bloque, cada uno declara una micro-meta. En el modo estricto, si alguien abandona el foco, la racha del grupo vuelve a cero: es el "Efecto Dominó".

> **Estado:** en desarrollo, fase 2 de 3. La fase 1 está terminada: ya están la planificación, las herramientas del repositorio, el esqueleto del servidor, el dominio de la sala con su reloj compartido, el contrato v1 (JSON Schema, ejemplos y tipos TypeScript generados) la API del servidor (REST y STOMP) y la web con el lobby y la sala: dos navegadores en la misma sala ven el mismo reloj, controlado por el anfitrión. La fase 2 empezó con los tests de punta a punta (Playwright) y suma micro-metas, presencia, reconexión robusta, el modo estricto completo y la moderación.

## Documentación

- [`SPEC.md`](SPEC.md): especificación técnica (alcance, dominio, contrato en tiempo real, testing y plan por fases).
- [`docs/adr/`](docs/adr/README.md): registro de decisiones de arquitectura y de producto.
- [`CLAUDE.md`](CLAUDE.md): guía para trabajar en el repo con Claude Code.

## Stack

Java 25 + Spring Boot 4 (Maven) · STOMP sobre WebSocket · React + Vite + TypeScript · monorepo con pnpm workspaces y un Makefile en la raíz.

## Primeros pasos

Requisitos:
- JDK 25. Maven no hace falta: lo descarga el Maven Wrapper (`apps/server/mvnw`).
- Node.js 26, la LTS actual (la versión está fijada en `engines` de `package.json`).
- pnpm 12 (la versión exacta está en `packageManager`).
- GNU Make.

```sh
make install   # instala las dependencias JS desde el lockfile
make hooks     # opcional: valida cada mensaje de commit en local
make dev       # levanta el servidor y la web juntos (http://localhost:5173)
make test      # servidor (tests, arquitectura, formato, cobertura), contrato y web (lint, tipos, tests)
make format    # formatea el código del servidor y de la web
make build     # construye la SPA y la empaqueta con el servidor en un único jar
make e2e       # tests de punta a punta con Playwright sobre ese jar (ver abajo)
make protocol  # regenera los tipos TypeScript desde los esquemas del contrato
make           # lista los comandos disponibles
```

Antes del primer `make e2e`, instalá los navegadores con `pnpm --filter web exec playwright install chromium webkit`. En Linux, WebKit necesita además algunas librerías del sistema: `pnpm --filter web exec playwright install-deps webkit` (pide sudo). Para correr un solo navegador: `make e2e ARGS='--project=chromium'`.

## Convenciones

- **Idiomas:** el código, los commits, los PRs y las ramas van en inglés. La UI y la documentación van en español.
- **Commits y títulos de PR:** siguen [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/) con scopes cerrados, por ejemplo `feat(server): add room lock command`. Lo valida commitlint en la CI y, si instalaste los hooks, también en local.
- **Ramas:** `<type>/<short-description>`.
- **Merge:** a `main` solo por PR y con squash. La descripción del PR usa la plantilla.

El detalle está en [SPEC §2, *Convenciones del repositorio*](SPEC.md#convenciones-del-repositorio) y en el [ADR 0025](docs/adr/0025-conventional-commits-en-ingles.md).

## Licencia

[MIT](LICENSE)
