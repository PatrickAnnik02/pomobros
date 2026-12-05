# Architecture Decision Records

Registro de las decisiones importantes de Pomobros, técnicas y de producto. Cada ADR explica el **contexto**, la **decisión**, las **alternativas consideradas** y las **consecuencias**.

## Proceso

- Un ADR por decisión. Se numera en orden y no se renumera.
- Un ADR aceptado **no se edita** para cambiar la decisión: se crea uno nuevo que lo reemplaza, y el viejo pasa a estado `Reemplazada por NNNN`. Se permiten correcciones menores (erratas, enlaces) y aclaraciones que **confirman** algo ya decidido sin cambiarlo (indicando la versión del SPEC en que se confirmó).
- Estados posibles: `Propuesta`, `Aceptada`, `Reemplazada por NNNN`, `Descartada`.
- Las decisiones resumidas en `SPEC.md` (§1.2 y §6) enlazan a su ADR.

## Índice

| N.º | Título | Estado |
|---|---|---|
| [0001](0001-reloj-autoritativo-con-deadlines-absolutos.md) | Reloj autoritativo en el servidor con deadlines absolutos | Aceptada |
| [0002](0002-stomp-sobre-websocket-nativo.md) | STOMP sobre WebSocket nativo, sin SockJS | Aceptada |
| [0003](0003-simple-broker-instancia-unica.md) | Simple broker en memoria e instancia única | Aceptada |
| [0004](0004-http-para-arranque-stomp-para-tiempo-real.md) | HTTP para el arranque, STOMP para el tiempo real | Aceptada |
| [0005](0005-token-opaco-de-reconexion.md) | Token opaco de reconexión y su almacenamiento en el cliente | Aceptada |
| [0006](0006-modo-de-sala-como-interfaz-sellada.md) | Modo de sala como interfaz sellada + `PhaseTimer` reutilizable | Aceptada |
| [0007](0007-arquitectura-hexagonal-liviana.md) | Arquitectura hexagonal liviana con dominio sin Spring | Aceptada |
| [0008](0008-lock-por-sala-y-version-monotonica.md) | Concurrencia: lock por sala y versión monotónica | Aceptada |
| [0009](0009-java-25-spring-boot-4.md) | Java 25 + Spring Boot 4 + hilos virtuales | Aceptada |
| [0010](0010-maven-en-lugar-de-gradle.md) | Maven en lugar de Gradle | Aceptada |
| [0011](0011-pnpm-workspaces-y-makefile.md) | pnpm workspaces y Makefile en la raíz | Aceptada |
| [0012](0012-contrato-en-json-schema.md) | Contrato en JSON Schema compartido | Aceptada |
| [0013](0013-estado-frontend-reducer-y-zustand.md) | Estado del frontend: reducer puro + Zustand | Aceptada |
| [0014](0014-epoch-ms-en-el-protocolo.md) | Epoch en milisegundos en el protocolo | Aceptada |
| [0015](0015-imagen-unica-mismo-origen.md) | Imagen única que sirve SPA y API desde el mismo origen | Aceptada (el proveedor de hosting se decide en la fase 3) |
| [0016](0016-idiomas-e-i18n.md) | Idiomas: código en inglés, UI y docs en español, i18n | Aceptada |
| [0017](0017-anfitrion-unico-con-traspaso.md) | Anfitrión único con traspaso automático | Aceptada |
| [0018](0018-racha-de-sala-y-efecto-domino.md) | Racha de sala y Efecto Dominó | Aceptada |
| [0019](0019-abandono-segun-tipo-de-cliente.md) | Abandono por desconexión según el tipo de cliente | Aceptada |
| [0020](0020-micro-meta-con-ventana-configurable.md) | Micro-meta con ventana configurable | Aceptada |
| [0021](0021-sin-chat-solo-link-externo.md) | Sin chat de texto en el MVP: solo link externo | Aceptada |
| [0022](0022-expulsion-de-participantes.md) | Expulsión de participantes por el anfitrión | Aceptada |
| [0023](0023-css-modules-y-tokens.md) | CSS Modules y variables CSS como tokens de diseño | Aceptada |
| [0024](0024-cierre-de-sala-a-nuevas-entradas.md) | Cierre de la sala a nuevas entradas | Aceptada |
| [0025](0025-conventional-commits-en-ingles.md) | Commits y PRs en inglés con Conventional Commits | Aceptada |

## Plantilla

```markdown
# NNNN. Título en forma de decisión

- **Estado:** Propuesta | Aceptada | Reemplazada por NNNN | Descartada
- **Fecha:** AAAA-MM-DD

## Contexto
Qué problema o fuerza obliga a decidir. Hechos, restricciones, supuestos.

## Decisión
Qué se decide, en voz activa y sin ambigüedad.

## Alternativas consideradas
- **Alternativa A** — por qué no.
- **Alternativa B** — por qué no.

## Consecuencias
- Positivas.
- Negativas o costos asumidos.
- Qué habilita o qué obliga a hacer después.
```
