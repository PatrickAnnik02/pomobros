# 0021. Sin chat de texto en el MVP: solo link externo

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El borrador v0.1 incluía un chat de texto por sala (bloqueado durante el foco, con historial y rate limiting). Los grupos de estudio ya suelen coordinarse en Discord, Meet u otras herramientas. Un chat propio suma superficie de abuso (moderación, XSS, spam), estado en memoria y casos de test, sin ser el diferencial del producto.

## Decisión
- **Se elimina el chat de texto del MVP**, junto con su historial, sus comandos, sus eventos y su política por fase.
- La sala tiene un campo opcional **`externalLink`**, que el anfitrión fija o borra en cualquier momento:
  - Se acepta **cualquier URL `https`**, validada en el servidor: URL absoluta, esquema `https`, host obligatorio, sin userinfo, sin caracteres de control, máximo 2048 caracteres, host IDN normalizado a Punycode.
  - La UI muestra **claramente el dominio** (`displayHost`) y pide **confirmación** antes de abrirlo (`target="_blank"`, `rel="noopener noreferrer"`).
- Un **chat de voz propio** queda registrado como posible funcionalidad futura (requeriría WebRTC, señalización y TURN/SFU).

## Alternativas consideradas
- **Mantener el chat de texto**: más complejidad y riesgo sin ser el núcleo del producto.
- **Lista de dominios permitidos para el link** (Discord, Meet, Zoom…): más restrictivo de lo necesario; mostrar el dominio y pedir confirmación cubre el riesgo de phishing con menos fricción.
- **Integración profunda con Discord o Meet** (embeds, bots): dependencia de terceros fuera del alcance.

## Consecuencias
- Menos superficie: el único texto libre del usuario son el apodo y la meta.
- Desaparecen los códigos `CHAT_*`, el evento `CHAT_MESSAGE` y el campo `chatEnabled`.
- La comunicación depende de una herramienta externa elegida por el grupo.
- Si se suma chat en el futuro, la política por fase se modela como una política más de `RoomMode` (ADR 0006).
