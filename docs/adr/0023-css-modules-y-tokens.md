# 0023. CSS Modules y variables CSS como tokens de diseño

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
La UI es pequeña pero debe ser accesible, responsive y tener tema claro y oscuro. Se busca no agregar costo de runtime ni un DSL extra.

## Decisión
CSS Modules (soporte nativo de Vite) para el scoping por componente, y variables CSS en `shared/ui` como tokens de diseño (colores, espaciado, tipografía, radios). Los temas se implementan cambiando las variables con `prefers-color-scheme` y un atributo en `<html>`.

## Alternativas consideradas
- **Tailwind CSS**: muy productivo, pero suma un DSL propio y clases largas en el JSX.
- **CSS-in-JS con runtime** (styled-components, Emotion): costo de render y complejidad con SSR futuro.

## Consecuencias
- CSS estándar, sin runtime, fácil de auditar para accesibilidad (contraste por token).
- Hay que mantener la disciplina de usar tokens y no valores sueltos (lint con stylelint).
