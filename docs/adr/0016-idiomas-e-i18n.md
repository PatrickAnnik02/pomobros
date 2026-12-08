# 0016. Idiomas: código en inglés, UI y docs en español, i18n

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El público inicial habla español, pero el proyecto es también un portfolio para un mercado internacional, y se espera ofrecer la UI en inglés y en otros idiomas más adelante. Mezclar idiomas en el código dificulta su lectura; agregar i18n a una UI con textos dispersos es costoso.

## Decisión
- **Inglés** para todo el código: identificadores, comentarios, nombres de eventos y comandos, campos, enums, códigos de error y payloads de ejemplo.
- **Español** para la UI y la documentación (SPEC, ADRs, README y `CLAUDE.md`, aclarado en SPEC v0.3).
- **i18n desde el día uno** con `react-i18next`: catálogos JSON por namespace en `apps/web/src/i18n/locales/es/`. En el MVP solo se entrega `es`.
- El servidor **no produce texto para el usuario final**: los errores llevan un `code` estable y la UI lo traduce (`errors.<CODE>`). Los campos `title`, `detail` y `message` del servidor están en inglés y son para desarrolladores.
- Fechas, horas y duraciones se formatean con `Intl`.
- Calidad: regla de lint `i18next/no-literal-string` en JSX, extracción de claves con `i18next-parser` en CI y pruebas con pseudo-localización. *Aclaración (SPEC v0.3): i18next-parser quedó deprecado y no soporta i18next 27; se usa su sucesor, i18next-cli (`extract --ci`), con el mismo objetivo (SPEC §2 y §7.1).*

## Alternativas consideradas
- **Textos escritos directamente en los componentes**: más rápido al principio, pero internacionalizar después obliga a revisar toda la UI.
- **FormatJS (react-intl)**: muy sólido con ICU MessageFormat; `react-i18next` tiene un ecosistema más amplio (detección de idioma, carga por namespaces, herramientas de extracción) y una curva más suave.
- **Código en español**: dificulta la colaboración y la lectura por terceros.

## Consecuencias
- Agregar un idioma es sumar un catálogo, sin tocar componentes.
- Disciplina obligatoria (el lint falla ante textos sueltos).
- Los mensajes de error del servidor no se traducen: la UI depende del catálogo de códigos, que se valida contra el esquema del contrato.
