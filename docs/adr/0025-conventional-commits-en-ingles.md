# 0025. Commits y PRs en inglés con Conventional Commits

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El código va en inglés y la documentación en español (ADR 0016), pero faltaba definir el idioma y el formato del historial de git. El repositorio es un portfolio: el historial es parte de lo que se muestra. Además, el contrato en `packages/protocol` es compartido por backend y frontend, y sus cambios incompatibles deben ser evidentes.

## Decisión
- **Mensajes de commit, títulos y descripciones de PR, y nombres de ramas en inglés.**
- Formato **Conventional Commits 1.0.0**: `<type>(<scope>)!: <subject>`.
  - Tipos: `feat`, `fix`, `docs`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `style`, `revert`.
  - Scopes cerrados: `server`, `web`, `protocol`, `infra`, `docs`, `adr`, `deps`, `repo`.
  - Subject en imperativo, en minúscula, sin punto final, con un máximo de 72 caracteres.
  - Los cambios incompatibles llevan `!` y un footer `BREAKING CHANGE:`; es obligatorio para cualquier cambio incompatible del contrato.
- **El título del PR sigue el mismo formato**, y el merge a `main` es por **squash** (un commit convencional por PR).
- Descripción del PR con la plantilla `.github/pull_request_template.md`: *Summary*, *Changes*, *Testing*, *Related ADRs / issues*, *Breaking changes*.
- Ramas `<type>/<short-description>` en kebab-case.
- **Verificación**: workflow `pr-title.yml` con commitlint (`@commitlint/config-conventional` + scopes del repo) sobre el título del PR y los commits; hook `commit-msg` local opcional con lefthook.

## Alternativas consideradas
- **Mensajes libres**: historial heterogéneo y sin información estructurada para changelogs.
- **Commits en español, como la documentación**: coherente con los docs, pero rompe la regla "todo lo que toca código va en inglés" y reduce la legibilidad para un público internacional.
- **gitmoji**: expresivo pero menos estándar y sin soporte directo de herramientas de versionado.
- **Merge commits o rebase sin squash**: conservan commits intermedios que no siempre cumplen el formato; el squash garantiza un commit válido por PR.

## Consecuencias
- Historial uniforme y legible, apto para generar changelogs y versionado semántico automáticos (por ejemplo, con release-please) más adelante.
- Los cambios incompatibles del protocolo quedan marcados en el historial.
- Se suman herramientas Node en la raíz (`package.json` de herramientas, `commitlint.config.js`, `lefthook.yml`) y un workflow de CI.
- Hay una pequeña fricción al escribir commits; la mitiga el hook local.
