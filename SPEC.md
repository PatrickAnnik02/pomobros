# Pomobros — Especificación técnica

| | |
|---|---|
| **Estado** | Borrador v0.3 — fase 1 en curso |
| **Fecha** | 2026-12-04 |
| **Alcance** | MVP: modo sincrónico |
| **ADRs** | [`docs/adr/`](docs/adr/README.md) |

Pomobros es un Pomodoro social para estudiar en grupo. Este documento define el alcance del MVP, la arquitectura, el modelo de dominio, el contrato en tiempo real, la estrategia de testing y el plan de entrega. Es un documento vivo: cada decisión importante se registra además como ADR en `docs/adr/`, y un cambio de decisión se hace con un ADR nuevo que reemplaza al anterior.

### Historial de cambios

| Versión | Cambios |
|---|---|
| v0.3 | Se confirman las reglas de expulsión (incluida la excepción anti-trampa del Dominó). Nuevo **cierre de la sala a nuevas entradas** (`room.lock` / `room.unlock`). Se confirma que el anfitrión que vuelve tras el traspaso sigue como miembro. Se confirman la retención móvil (2 h) y la expiración de la sala (15 min). Se confirma que, con la sala cerrada, los retirados (por salida, gracia o retención) vuelven con su token; en consecuencia, los apodos quedan reservados por su registro mientras viva la sala y el cliente conserva el token tras "Salir". **Convenciones del repositorio**: commits y PRs en inglés con Conventional Commits. ADRs 0024 y 0025. Se suman a la estructura del repo `CLAUDE.md` (guía para Claude Code), `README.md`, `.editorconfig` y `.gitignore`. Bootstrap del monorepo: versiones de Node y pnpm, política de dependencias JS y comandos `make install` / `make hooks` (§2). Scaffold del servidor: versiones de Java, Boot y Maven, formato con palantir-java-format, compatibilidad verificada con JUnit 6 y comandos `make test` / `make format` (§2). Reloj: el skip del recreo del último ciclo pasa a `Finished`; `phaseSeq` aumenta con cada cambio de estado; contrato de `PhaseTimer` (§3.3). Value objects de la sala: decodificación Crockford de `RoomCode`, apodos sin controles bidireccionales, mínimo de 1 s con duraciones cortas, normalización de `ExternalLink` y campo en los errores de validación (§3.2, §4.2); sin caracteres invisibles en el código (§7.2). Agregado `Room` y modo sincrónico: contrato de `Room` (catch-up previo, `version = 0` al crear, orden de los rechazos), el rol se deriva de `hostId`, `RoomRules` para las constantes de dominio, `TokenHash` en hexadecimal (§3.2, §3.3); nuevo evento **`TIMER_RESET`** y `TIMER_FINISHED` también por skip del último recreo (§3.5, §4.6); al unirse, `ROOM_FULL` se informa antes que `NICKNAME_TAKEN` (§4.2); los modos viven en el paquete de `RoomMode`, porque una interfaz sellada sin módulos solo admite clases de su paquete (§2). Protocolo v1: el esquema cubre lo que implementa la fase 1 y la fase 2 lo amplía sin romper (§4.1); organización de `packages/protocol` y convención de ejemplos (§2); `POST /participants` responde lo mismo que `POST /api/rooms` y emite `PARTICIPANT_JOINED` (§4.2, §4.6); en la fase 2, una identidad nueva figura `DISCONNECTED` hasta su primer `CONNECT` (§5.3); `COMMAND_REJECTED` con `commandId: null` si el comando no se pudo leer (§4.6); `make protocol`, la parte JS de `make test` y el workflow `web` (§2, §7.3). Scaffold de la web: versiones y herramientas de `apps/web`, con TypeScript 6.0.3 porque typescript-eslint todavía no soporta TypeScript 7; i18next-cli reemplaza a i18next-parser, que sus autores deprecaron; claves tipadas; `make dev`, `make build` (perfil Maven `spa`), el `lint` de `make test` y Prettier en `make format` (§2, §7.1, §7.3). Códigos genéricos `BAD_REQUEST` (errores HTTP que responde Spring MVC) e `INTERNAL_ERROR` (fallas inesperadas): toda respuesta de error lleva `code` (§4.2, §4.6). Servicio, REST y STOMP: el `CONNECT` lleva `x-pomobros-room-id`; un rechazo de STOMP es un frame `ERROR` con el código en el header `message`, y se suma el código `FORBIDDEN_DESTINATION` (§4.3, §4.6); puede llegar un evento antes del snapshot, ya incluido en él (§4.3); orígenes permitidos del endpoint WS configurables (§4.3); un código con formato inválido responde `404`, `joinUrl` sale de `pomobros.public-url` y los requests y comandos se leen con reglas estrictas (§4.2, §4.4); `commandId` debe ser un UUID v4 y un duplicado se ignora sin respuesta (§4.4); `DeadlineScheduler` programa un único despertar por sala en el próximo plazo, y la guarda es el propio `advanceIfDue` (§5.2); qué cubre el golden del contrato en el servidor (§7.1); paquetes `protocol/`, `config/` y `token/` de la infraestructura y archivos de configuración por perfil (§2). Lobby y sala: router, cliente STOMP y estado de la web (react-router, @stomp/stompjs, Zustand) y carpeta `shared/api/` (§2); claves de traducción literales y plurales del español con `_many` (§2); `GET /r/{code}` sirve la SPA (§4.2); qué implementa la fase 1 de la reconexión en el cliente (§5.4). E2E con Playwright: `make e2e` sobre el jar único con la SPA en modo `e2e`, perfil `e2e` en `:8090`, proyectos, textos del catálogo y medición del "mismo segundo"; workflow `e2e` (§2, §3.2, §7.3). |
| v0.2 | Gracia de 60 s solo en escritorio; en móvil solo cuenta la salida explícita (con detección del tipo de cliente). Tiempo de micro-meta configurable (sin meta / 30 / 60 / 90 s). **Se elimina el chat de texto**; queda solo el link externo, validado. Expulsión de participantes por el anfitrión. Capacidad fija de 16. Código y protocolo en inglés; UI y docs en español con i18n. **Maven** en lugar de Gradle. Se crean los ADRs. |
| v0.1 | Primer borrador. |

---

## Índice

1. [Visión y alcance del MVP](#1-visión-y-alcance-del-mvp)
2. [Estructura del monorepo](#2-estructura-del-monorepo)
3. [Modelo de dominio](#3-modelo-de-dominio)
4. [Contrato HTTP y WebSocket (STOMP)](#4-contrato-http-y-websocket-stomp)
5. [Sincronización del reloj, desconexiones y reconexiones](#5-sincronización-del-reloj-desconexiones-y-reconexiones)
6. [Decisiones técnicas](#6-decisiones-técnicas)
7. [Estrategia de testing](#7-estrategia-de-testing)
8. [Plan en 3 fases](#8-plan-en-3-fases)
9. [Preguntas abiertas](#9-preguntas-abiertas)

---

## 1. Visión y alcance del MVP

### 1.1 Visión

Estudiar solo cuesta; estudiar "con alguien", aunque sea a distancia, genera compromiso. Pomobros ofrece salas efímeras donde un grupo comparte un ciclo Pomodoro, declara qué va a lograr en cada bloque y se sostiene mutuamente. El **modo de sala** es el punto de variación del producto: el MVP implementa el **modo sincrónico** (todos comparten el mismo reloj en vivo), y la arquitectura está pensada para sumar modos no sincrónicos (cooperativo, "biblioteca" con relojes individuales, etc.) sin reescribir el núcleo.

### 1.2 Decisiones de producto confirmadas

| Tema | Decisión | ADR |
|---|---|---|
| Control del reloj | Solo el **anfitrión** (quien crea la sala) inicia, pausa, reanuda, salta y detiene. Si sale o pasa **60 s desconectado** (también en móvil), el rol pasa al participante conectado **más antiguo**. Si el anfitrión original vuelve, sigue como **miembro**: el rol queda en quien lo recibió. | [0017](docs/adr/0017-anfitrion-unico-con-traspaso.md) |
| Racha | **Contador de la sala**: bloques de foco seguidos que completó el grupo en la sesión actual. Vive y muere con la sala. `stop` fuera del modo estricto la conserva. | [0018](docs/adr/0018-racha-de-sala-y-efecto-domino.md) |
| Modo estricto ("Efecto Dominó") | Durante el foco estricto **no se puede pausar ni saltar**; `stop` cuenta como abandono del anfitrión. Quien entra durante un foco **no queda comprometido** con ese bloque. El aviso muestra **el apodo** de quien abandonó. | [0018](docs/adr/0018-racha-de-sala-y-efecto-domino.md) |
| Abandono por desconexión | **Escritorio**: abandona quien se desconecta y no vuelve en **60 s**. **Móvil**: la desconexión nunca cuenta como abandono; solo la salida explícita. | [0019](docs/adr/0019-abandono-segun-tipo-de-cliente.md) |
| Micro-meta | El anfitrión elige por sala el tiempo para escribirla: **sin meta** (se omite el paso), **30 s**, **60 s** o **90 s**. Escribirla es opcional; en el recreo cada uno marca si la cumplió. Las metas son visibles para todos. | [0020](docs/adr/0020-micro-meta-con-ventana-configurable.md) |
| Comunicación | **No hay chat de texto.** La sala tiene un campo opcional de **link externo** (`https`, validado en el servidor); la UI muestra el dominio antes de abrirlo. Un chat de voz propio es una posible funcionalidad futura. | [0021](docs/adr/0021-sin-chat-solo-link-externo.md) |
| Moderación | El anfitrión puede **expulsar** participantes: el expulsado no vuelve con su token ni con su apodo, y la expulsión no dispara el Dominó salvo la excepción anti-trampa (§3.4). | [0022](docs/adr/0022-expulsion-de-participantes.md) |
| Cierre a nuevas entradas | El anfitrión puede **cerrar la sala a nuevas entradas** y volver a abrirla en cualquier momento. Quienes ya tienen su token pueden seguir reconectándose. | [0024](docs/adr/0024-cierre-de-sala-a-nuevas-entradas.md) |
| Presencia | Retención de **2 h** para participantes móviles desconectados; la sala se cierra **15 min** después de quedarse sin participantes no retirados. | [0019](docs/adr/0019-abandono-segun-tipo-de-cliente.md) |
| Capacidad | **16** participantes por sala, fija. | — |
| Idiomas | Código, identificadores, eventos y payloads en **inglés**. UI y documentación en **español**, con textos de UI centralizados para i18n. | [0016](docs/adr/0016-idiomas-e-i18n.md) |

### 1.3 Qué entra en el MVP

**Salas**
- Crear sala con apodo → el creador es anfitrión. Se obtiene un **código corto** (6 caracteres) y un **link** (`/r/K7M2QX`).
- Unirse con código o link + apodo. Sin login ni cuentas.
- Configuración al crear: tiempo de micro-meta (sin meta / 30 / 60 / 90 s), foco, recreo corto, recreo largo, cada cuántos ciclos toca el recreo largo, modo estricto y link externo. Las duraciones y el modo estricto solo los puede editar el anfitrión con el reloj detenido; el link, en cualquier momento.
- Capacidad fija de **16** participantes no retirados (conectados + desconectados en espera).
- **Link externo** opcional (Discord, Meet, etc.): cualquier URL `https` validada en el servidor; la UI muestra el dominio de forma destacada y pide confirmación antes de abrirlo.
- **Expulsión** de participantes por el anfitrión.
- **Cierre de la sala a nuevas entradas** (y reapertura) por el anfitrión.
- Expiración automática de salas sin participantes.

**Reloj sincrónico autoritativo**
- El servidor es la única fuente de verdad del estado del reloj y de las transiciones de fase.
- Ciclo: `[PLANNING →] FOCUS → SHORT_BREAK | LONG_BREAK → [PLANNING →] FOCUS …` (`PLANNING` existe solo si la sala tiene micro-meta).
- El anfitrión puede pausar, reanudar, saltar fase y detener, con las restricciones del modo estricto (§3.4).
- Todos los clientes ven el mismo estado con una desviación objetivo menor a 250 ms en redes estables.

**Micro-metas** (si la sala las tiene activadas)
- Durante la planificación del ciclo N cada participante puede escribir y editar su meta para el ciclo N.
- Durante el recreo posterior al foco N, cada uno marca su meta como cumplida o no cumplida.

**Modo estricto ("Efecto Dominó")**
- Si un participante comprometido con el bloque de foco lo abandona, **la racha del grupo vuelve a 0** y todos ven el aviso con su apodo.

**Presencia y resiliencia**
- Estado de conexión de cada participante visible (conectado, desconectado o se fue), con un ícono que indica si está en móvil.
- Reconexión automática con el mismo participante (recargar la pestaña no te saca de la sala).

### 1.4 Qué queda explícitamente afuera del MVP

| Fuera de alcance | Motivo o dónde aparece |
|---|---|
| **Chat de texto** (e historial de mensajes) | Se eliminó: la coordinación se delega en el link externo ([ADR 0021](docs/adr/0021-sin-chat-solo-link-externo.md)). |
| **Chat de voz propio** | Posible funcionalidad futura; requiere WebRTC, señalización y probablemente un servidor TURN/SFU. |
| Cuentas, login y perfiles | El valor central no lo requiere; añade fricción. |
| Base de datos y persistencia | Las salas viven en memoria; el diseño deja el puerto listo ([ADR 0007](docs/adr/0007-arquitectura-hexagonal-liviana.md)). |
| Historial o estadísticas entre sesiones | Requiere identidad persistente. |
| Otros modos de sala (cooperativo, biblioteca) | Se diseña el punto de extensión (§3.6), no se implementan. |
| PWA, offline, notificaciones push | Fase posterior; en la fase 3 solo se deja el manifest como base. |
| Escalado horizontal (varias instancias) | Una instancia alcanza para el MVP; el camino de escalado está documentado ([ADR 0003](docs/adr/0003-simple-broker-instancia-unica.md)). |
| Baneo persistente (por IP o identidad) | Sin cuentas no hay identidad estable; la expulsión del MVP revoca el token y bloquea el apodo, y el cierre a nuevas entradas impide el reingreso con otro apodo (§3.4). |
| Salas privadas con contraseña o con aprobación de ingreso | El código corto con límite de intentos, más el cierre a nuevas entradas, alcanzan para el MVP. |
| Duraciones distintas por participante | Contradice el modo sincrónico. |
| UI en otros idiomas | La infraestructura de i18n está desde el día uno, pero solo se entrega el catálogo `es`. |

### 1.5 Requisitos no funcionales (objetivos del MVP)

| Atributo | Objetivo |
|---|---|
| Latencia de difusión de eventos (servidor → clientes, misma región) | p95 < 150 ms |
| Desviación del reloj mostrado entre dos clientes | < 250 ms (red estable) |
| Capacidad por instancia | 200 salas × 8 participantes sin degradación (validado con prueba de carga, fase 3) |
| Recuperación tras un corte de red breve | Automática, sin acción del usuario, conservando la identidad |
| Accesibilidad | Teclado completo; cambios de fase anunciados con `aria-live`; contraste AA |
| Navegadores | Las dos últimas versiones de Chrome, Firefox, Safari y Edge; Safari iOS y Chrome Android |
| i18n | Ningún texto visible escrito directamente en los componentes (lo verifica el lint); fechas y duraciones formateadas con `Intl` |

---

## 2. Estructura del monorepo

```
pomobros/
├── apps/
│   ├── server/                         # Spring Boot (Java 25, Maven)
│   │   ├── pom.xml                     # parent: spring-boot-starter-parent
│   │   ├── mvnw, mvnw.cmd, .mvn/wrapper/   # Maven Wrapper (versión y checksum fijados)
│   │   └── src/
│   │       ├── main/java/dev/pomobros/
│   │       │   ├── PomobrosApplication.java
│   │       │   ├── shared/             # ids, errores, utilidades sin dependencia de Spring
│   │       │   └── room/
│   │       │       ├── domain/         # NÚCLEO PURO: sin Spring, sin Jackson, sin I/O
│   │       │       │   ├── Room.java, Participant.java, RoomSettings.java, ExternalLink.java, ...
│   │       │       │   ├── timer/      # PhaseTimer, TimerState (sealed), Phase, PhasePlan
│   │       │       │   ├── mode/       # RoomMode (sealed), SynchronousMode (MVP), políticas, ModeCommand
│   │       │       │   └── event/      # DomainEvent (sealed)
│   │       │       ├── application/    # casos de uso + puertos
│   │       │       │   ├── RoomService.java, RoomLocks.java, RoomAccess.java
│   │       │       │   └── port/       # RoomRepository, DeadlineScheduler, RoomEventPublisher, TokenIssuer
│   │       │       └── infrastructure/ # adaptadores
│   │       │           ├── config/     # wiring de los casos de uso, propiedades pomobros.*, Jackson estricto
│   │       │           ├── protocol/   # DTOs del contrato (REST y STOMP) y su traducción desde el dominio
│   │       │           ├── web/        # REST (crear, unirse, salir) + Problem Details; SPA en /r/{code}
│   │       │           ├── ws/         # config STOMP, controlador de comandos, interceptor de auth, presencia
│   │       │           ├── persistence/# InMemoryRoomRepository
│   │       │           ├── scheduling/ # DeadlineScheduler sobre TaskScheduler, barrido de seguridad
│   │       │           └── token/      # TokenIssuer con SecureRandom
│   │       ├── main/resources/         # application.yml, application-dev.yml, application-e2e.yml
│   │       └── test/                   # *Test (Surefire) y *IT (Failsafe), ver §7; resources/: application-test.yml y un static/index.html de prueba
│   └── web/                            # React + Vite + TypeScript
│       ├── package.json
│       ├── index.html
│       ├── vite.config.ts              # proxy /api y /ws → :8080 en desarrollo; configuración de Vitest
│       ├── tsconfig.json               # solución: tsconfig.app.json (src) + tsconfig.node.json (configs) + tsconfig.e2e.json (e2e)
│       ├── eslint.config.ts            # ESLint + typescript-eslint + i18next/no-literal-string
│       ├── i18next.config.ts           # extracción y chequeo de claves (i18next-cli)
│       ├── playwright.config.ts        # E2E: proyectos (Chromium, WebKit, iPhone 15) y el jar único como webServer
│       ├── e2e/                        # escenarios de Playwright (*.spec.ts) y support/ (fixtures, textos del catálogo es)
│       └── src/
│           ├── main.tsx
│           ├── app/                    # router, providers, layout
│           ├── test/                   # setup de Vitest (jest-dom, jest-axe, i18n), fixtures del protocolo, cliente STOMP falso
│           ├── features/
│           │   ├── lobby/              # crear y unirse
│           │   └── room/               # reloj, participantes, metas, link externo, moderación
│           ├── i18n/                   # configuración de i18next y claves tipadas
│           │   └── locales/es/         # catálogos JSON por namespace (common, room, errors…)
│           ├── realtime/               # cliente STOMP, clockSync, clientKind, RoomConnection
│           ├── state/                  # roomReducer (puro) + store
│           └── shared/
│               ├── api/                # cliente HTTP tipado (Problem Details → ApiError) y códigos de error
│               └── ui/                 # componentes base, tokens de diseño
├── packages/
│   └── protocol/                       # FUENTE DE VERDAD del contrato
│       ├── schemas/                    # JSON Schema 2020-12
│       │   ├── common, timer, room     # tipos compartidos ($defs): ids, ErrorCode, reloj, settings, participantes
│       │   ├── rest/                   # cuerpos y respuestas HTTP, Problem Details
│       │   └── ws/                     # client-commands (catálogo de comandos) y server-message (todos los mensajes)
│       ├── examples/                   # fixtures "golden" de BE y FE: <esquema>/<caso>.json
│       ├── scripts/generate.mjs        # genera src/generated/ (con --check, solo compara)
│       ├── src/generated/              # tipos TS generados (no se editan a mano); src/index.ts los exporta
│       └── test/                       # contrato: Vitest + Ajv; chequeos de tipos con tsc
├── docs/
│   ├── adr/                            # Architecture Decision Records (índice en README.md)
│   └── diagrams/
├── infra/
│   └── docker/                         # Dockerfile multi-stage, compose de desarrollo
├── .github/
│   ├── workflows/                      # CI: server, web, e2e, pr-title
│   └── pull_request_template.md        # plantilla de PR (en inglés)
├── .claude/settings.json               # configuración de Claude Code (atribución desactivada)
├── .editorconfig
├── .gitattributes                      # finales de línea (LF; CRLF solo para .cmd)
├── .gitignore
├── CLAUDE.md                           # guía para Claude Code: índice de este SPEC y reglas que valen siempre
├── Makefile                            # punto de entrada único (ver abajo)
├── package.json                        # raíz: solo herramientas del repo (commitlint, lefthook)
├── commitlint.config.js                # @commitlint/config-conventional + scopes del repo
├── lefthook.yml                        # hook commit-msg local (opcional, mismo chequeo que la CI)
├── pnpm-workspace.yaml                 # apps/web + packages/protocol; scripts de instalación aprobados
├── pnpm-lock.yaml
├── README.md                           # presentación del proyecto (convenciones en la fase 1, portfolio en la fase 3)
├── SPEC.md
└── LICENSE
```

**Comandos (Makefile):**

| Comando | Qué hace |
|---|---|
| `make` / `make help` | Lista los comandos disponibles |
| `make install` | `pnpm install --frozen-lockfile` (herramientas del repo y paquetes JS) |
| `make hooks` | Instala los hooks locales opcionales (`lefthook install`) |
| `make dev` | `apps/server/mvnw spring-boot:run -Dspring-boot.run.profiles=dev` + `pnpm --filter web dev` en paralelo (Ctrl+C corta los dos); la SPA queda en `http://localhost:5173` |
| `make test` | `apps/server/mvnw verify` (unit + integración + ArchUnit + Spotless + JaCoCo) y, en los paquetes JS, `pnpm -r check:generated`, `lint`, `typecheck` y `test` |
| `make format` | `apps/server/mvnw spotless:apply` y Prettier en `apps/web` |
| `make e2e` | `pnpm --filter web build:e2e` (la SPA en modo `e2e`) → `mvnw -DskipTests -Pspa package` → `pnpm --filter web e2e`: Playwright levanta ese jar con el perfil `e2e` en `:8090` y corre los escenarios. `ARGS` pasa opciones a Playwright, por ejemplo `make e2e ARGS='--project=chromium'` |
| `make build` | `pnpm --filter web build` → `mvnw -DskipTests -Pspa package`: el perfil `spa` copia `apps/web/dist` a `static/` del jar (en `prepare-package`), así un único jar sirve la SPA, `/api` y `/ws` |
| `make protocol` | Regenera los tipos TS desde los esquemas (`pnpm --filter @pomobros/protocol generate`) |

`make install` y `make hooks` existen desde el bootstrap del monorepo; `make test` y `make format`, desde el scaffold del servidor; `make protocol` y la parte JS de `make test`, desde el protocolo v1; `make dev`, `make build`, el `lint` de `make test` y la parte web de `make format`, desde el scaffold de la web. `make e2e`, con los primeros tests de Playwright, al iniciar la fase 2. La parte JS de `make test` necesita las dependencias instaladas (`make install`).

**Herramientas Java:**
- **Versiones:** Java 25 (Temurin en la CI), Spring Boot 4.2.0 (parent) y Maven 3.10.2 vía Maven Wrapper 3.3.4 en modo `only-script`. El wrapper verifica la descarga de Maven con `distributionSha256Sum`.
  - Los plugins y librerías que Boot no gestiona fijan su versión exacta en las `properties` del `pom.xml`.
  - El `maven-enforcer-plugin` exige Java 25 o superior y Maven 3.9 o superior.
- **Formato:** Spotless con palantir-java-format (120 columnas, mejor legibilidad con lambdas y streams que google-java-format). `make format` aplica el formato y `verify` falla si el código no está formateado.
  - El formateador convierte los escapes `\uXXXX` de los strings en el carácter literal. Por eso los caracteres invisibles o parecidos a otros se escriben con `Character.toString(codePoint)`.
- **Agentes de test:** Mockito se carga como `-javaagent` en Surefire y Failsafe, en lugar de dinámicamente; los JDK recientes lo advierten y los futuros lo prohíben. El `argLine` conserva `@{argLine}` para el agente de JaCoCo.
- **Compatibilidad verificada** al iniciar la fase 1 (ADR 0009): Boot 4.2 trae JUnit 6.1.
  - ArchUnit 1.5.1, jqwik 1.10.2 y PIT 1.30.2 (con `pitest-junit5-plugin` 1.2.3) funcionan con Java 25 y JUnit 6.
  - PIT necesita `parseSurefireArgLine=false`, porque no interpreta `@{argLine}`.
  - Gatling se verifica al incorporarlo, en la fase 3.
- **Contrato:** networknt json-schema-validator 3.0.9 (sobre Jackson 3, como Boot 4) valida los ejemplos del protocolo y, más adelante, cada DTO serializado.

**Herramientas JS:**
- **Versiones:** Node.js 26 (LTS), fijado en `engines` de `package.json`, que la CI usa como `node-version-file`. pnpm 12, con la versión exacta en `packageManager`. Las dependencias se fijan con versión exacta y el lockfile se commitea.
- **Antigüedad mínima de las versiones:** pnpm rechaza versiones recién publicadas, como protección contra ataques a la cadena de suministro. Esa protección no se saltea con excepciones (`minimumReleaseAgeExclude`): si la versión más nueva es demasiado reciente, se usa la anterior.
- **Scripts de instalación:** se aprueban o rechazan uno por uno en `allowBuilds` de `pnpm-workspace.yaml`. Por ejemplo, el `postinstall` de lefthook se rechaza porque los hooks son opcionales y se instalan con `make hooks`.
- **Protocolo:** TypeScript 7.0.2, json-schema-to-typescript 16.0.0, Ajv 8.20.0 (modo estricto, draft 2020-12) y Vitest 5.1.2.
  - Los tipos se generan en un único módulo, a partir de una raíz virtual que referencia todos los esquemas, así un tipo compartido se declara una sola vez. Cada tipo con nombre sale del `title` de su esquema.
  - Un `$ref` no lleva otras palabras clave al lado (por ejemplo, `description`): el generador lo tomaría como un tipo nuevo y lo duplicaría (`EpochMs1`). Un test lo impide.

- **Web:** React 19.3.1, Vite 8.4.1 con `@vitejs/plugin-react` 6.3.1, react-i18next 18.0.3 sobre i18next 27.2.11.
  - **TypeScript 6.0.3**, no 7.0.2 como el protocolo: ESLint lee TypeScript con typescript-eslint (8.75.0), que soporta hasta la 6.0. TypeScript 7.0, el compilador nativo, no tiene la API clásica del compilador hasta la 7.1. Cuando typescript-eslint soporte una versión 7 estable, la web pasa a esa versión.
  - ESLint 10 con `strictTypeChecked` y `stylisticTypeChecked` de typescript-eslint, las reglas de hooks de React y `i18next/no-literal-string` en JSX (sin excepciones fuera de los tests). Prettier 3.10 da el formato; `eslint-config-prettier` apaga las reglas de estilo que se le superponen.
  - Claves de traducción tipadas: `t('app.name')` y `t('errors:ROOM_FULL')` se verifican contra el catálogo `es` en tiempo de compilación. Las claves se escriben literales, para que el chequeo las vea: por ejemplo, el nombre de cada fase sale de un `switch` y no de `` t(`phase.${phase}`) ``. Las de `errors` son la excepción, porque se buscan por el código del servidor.
  - Los plurales siguen las reglas de `Intl.PluralRules`: en español, cada clave con `count` lleva `_one`, `_many` y `_other`.
  - i18next-cli 1.97 (`extract --ci`) falla si una clave usada no está en `es` o si hay claves huérfanas. Además de fallar, deja el catálogo corregido (claves agregadas o quitadas, y en su orden), así que en local alcanza con revisar el diff. Las claves de `errors` se buscan por el `code` del servidor y quedan fuera de esa regla; un test verifica que coincidan con los códigos del protocolo.
  - Tests: Vitest 5.1.2 con jsdom, React Testing Library, jest-dom y jest-axe.
  - Estilos: CSS Modules y tokens en `shared/ui/tokens.css` ([ADR 0023](docs/adr/0023-css-modules-y-tokens.md)).
  - Rutas con react-router 8.5.3: `/` (lobby) y `/r/:code` (sala). Tiempo real con @stomp/stompjs 7.5.0. Estado de la sala con Zustand 5.1.0 ([ADR 0013](docs/adr/0013-estado-frontend-reducer-y-zustand.md)): un store por sala que envuelve a `roomReducer`.
  - E2E: Playwright 1.65.2 (`@playwright/test`), en `e2e/` (*.spec.ts; Vitest solo toma `src/**/*.test.*`).
    - Corren sobre el jar único, como en producción: la SPA, `/api` y `/ws` en un mismo origen. La SPA se construye con `vite build --mode e2e`, que es un build de producción cuyo formulario acepta fracciones de minuto, como en `make dev` (§3.2). Playwright levanta el jar con el perfil `e2e` (`:8090`, aparte de `make dev`) como `webServer`.
    - Tres proyectos: `chromium` (Desktop Chrome), `webkit` (Desktop Safari) y `mobile` (`devices['iPhone 15']`). Cada persona de un escenario es un contexto nuevo (`newPerson()`), con las opciones de su proyecto.
    - Los tests buscan la UI por rol y por los textos del catálogo `es`, con las mismas claves tipadas que la app: renombrar una clave rompe la compilación, y cambiar un texto no rompe un test. Por eso los catálogos se importan con `with { type: 'json' }`, que Node exige.
    - "El mismo segundo" se mide: cada contexto anota cuándo empieza a mostrar cada segundo (un `MutationObserver` sobre el reloj) y la diferencia entre contextos no puede superar los 100 ms.
    - Sin reintentos: un escenario que solo pasa al segundo intento es un bug. Ante un fallo quedan el trace y el video.
    - Navegadores: `pnpm --filter web exec playwright install chromium webkit`. En Linux, WebKit necesita librerías del sistema (`playwright install-deps`, con sudo; la CI usa `--with-deps`).
  - `pnpm --filter web <script>`: `dev`, `build`, `build:e2e`, `lint` (ESLint + Prettier + claves), `format`, `typecheck`, `test`, `e2e`.

**Integración del contrato con Maven:** `apps/server/pom.xml` declara `../../packages/protocol` como `testResource` (con `targetPath` `protocol/`, solo `schemas/` y `examples/`). Así los tests del backend leen esquemas y ejemplos desde el classpath, sin copiarlos.

**Convención de los ejemplos:** `examples/<esquema>/<caso>.json` se valida contra `schemas/<esquema>.schema.json`, y `examples/<catálogo>/<clave>/<caso>.json` contra la propiedad `<clave>` de un esquema catálogo (por ejemplo, `examples/ws/client-commands/timer.skip/basic.json`). Los tests de ambos lados aplican la misma regla, y fallan si un mensaje, un comando o un esquema de request o respuesta no tiene ejemplo. Cada esquema tiene un `$id` bajo `https://pomobros.app/protocol/v1/` que coincide con su ruta.

**Cómo crece la estructura:**
- **Nuevo modo de sala**: una clase nueva en `room/domain/mode/` (sin módulos JPMS, una interfaz sellada solo admite clases de su mismo paquete; las piezas propias del modo pueden ir en un subpaquete) + sus comandos y eventos en `packages/protocol/schemas/` + una carpeta `features/room/modes/<modo>/` en el frontend. No se toca `Room`, ni la infraestructura WS, ni el repositorio.
- **Módulos Maven**: si el dominio crece, `apps/server` puede convertirse en un multi-módulo (`pomobros-domain`, `pomobros-app`) con un POM agregador; los límites de paquetes que ya impone ArchUnit hacen barato ese cambio.
- **PWA**: se suma en `apps/web` (manifest + service worker con `vite-plugin-pwa`); si diverge mucho del web, puede extraerse a `apps/pwa` reutilizando `packages/protocol` y un futuro `packages/client-core` (realtime + state + i18n).
- **Persistencia**: un adaptador nuevo en `infrastructure/persistence/` que implemente `RoomRepository`; el dominio no cambia.

### Convenciones del repositorio

Detalle y justificación en el [ADR 0025](docs/adr/0025-conventional-commits-en-ingles.md).

**Idiomas** ([ADR 0016](docs/adr/0016-idiomas-e-i18n.md))

| Artefacto | Idioma |
|---|---|
| Código, identificadores, comentarios, nombres de eventos y comandos, payloads | Inglés |
| Mensajes de commit, títulos y descripciones de PR, nombres de ramas | Inglés |
| UI (vía catálogos i18n), SPEC, ADRs, README, `CLAUDE.md` | Español |

**Mensajes de commit: [Conventional Commits 1.0.0](https://www.conventionalcommits.org/en/v1.0.0/)**

```
<type>(<scope>)!: <subject>

<body>

<footer>
```

- **`type`**: `feat`, `fix`, `docs`, `refactor`, `perf`, `test`, `build`, `ci`, `chore`, `style`, `revert`.
- **`scope`** (opcional, de una lista cerrada): `server`, `web`, `protocol`, `infra`, `docs`, `adr`, `deps`, `repo`.
- **`subject`**: en modo imperativo y en minúscula, sin punto final, con un máximo de 72 caracteres en la primera línea. Ejemplos: `feat(server): add room lock command`, `fix(web): keep countdown monotonic after tab resume`.
- **`body`**: explica *qué* y *por qué* (no *cómo*). Líneas de hasta 100 caracteres.
- **Cambios incompatibles**: `!` después del tipo o scope, y un footer `BREAKING CHANGE: <descripción>`. Es **obligatorio** ante cualquier cambio incompatible del contrato (`packages/protocol`): renombrar o quitar campos, eventos o comandos, o cambiar su semántica.
- **Referencias**: footers `Refs: #123`, `Closes: #123`; las decisiones con ADR se citan en el body (`See ADR 0024.`).

**Pull requests**
- El **título del PR** sigue el mismo formato que un commit, porque es el mensaje del commit que llega a `main`.
- La **descripción** usa la plantilla `.github/pull_request_template.md`, en inglés: *Summary*, *Changes*, *Testing*, *Related ADRs / issues*, *Breaking changes*.
- Merge por **squash** a `main` (historial lineal: un commit convencional por PR). `main` está protegida (§7.3).

**Ramas**: `<type>/<descripcion-corta>` en inglés y kebab-case; por ejemplo, `feat/room-lock` o `fix/clock-drift-on-resume`.

**Verificación automática**
- CI (`pr-title.yml`): valida el título del PR con commitlint (`@commitlint/config-conventional` + la lista de scopes de `commitlint.config.js`) y los mensajes de todos los commits del PR.
- Local (opcional): hook `commit-msg` con lefthook, que ejecuta el mismo commitlint. Se instala con `make hooks`.
- commitlint no puede exigir el footer `BREAKING CHANGE:` en el título del PR, porque el título no tiene footer: ese footer va en la descripción del PR, que se convierte en el cuerpo del commit de squash, y se controla en la revisión.
- El formato convencional habilita, más adelante, un changelog y versionado automáticos (por ejemplo, con release-please); no forma parte del MVP.

---

## 3. Modelo de dominio

### 3.1 Lenguaje ubicuo

La documentación usa los términos en español; el código usa el identificador en inglés de la segunda columna.

| Término | Identificador | Definición |
|---|---|---|
| **Sala** | `Room` | Agregado raíz. Agrupa participantes, configuración, metas, racha, link externo y un modo. |
| **Modo** | `RoomMode` | Estrategia que define cómo se estructura el tiempo en la sala. MVP: `SYNCHRONOUS`. |
| **Ciclo** | `cycle` | [Planificación +] foco + recreo. Numerado desde 1. |
| **Fase** | `Phase` | `PLANNING`, `FOCUS`, `SHORT_BREAK`, `LONG_BREAK`. `PLANNING` solo existe si la sala tiene micro-meta. |
| **Reloj de fases** | `PhaseTimer` | Máquina de estados reutilizable que recorre las fases según un `PhasePlan`. No sabe nada de salas ni de participantes. |
| **Bloque** | `Block` | Una fase `FOCUS` concreta (ciclo N). Termina `COMPLETED`, `SKIPPED` o `BROKEN`. |
| **Comprometidos** | `committed` | Participantes conectados en el instante en que empieza el foco N. Son a quienes se exige permanecer en modo estricto. |
| **Racha** | `Streak` | `current` (bloques completados seguidos) y `best` (máximo de la sesión). |
| **Efecto Dominó** | `Domino` | En modo estricto, el abandono de un comprometido rompe el bloque y pone `streak.current = 0`. |
| **Tipo de cliente** | `ClientKind` | `DESKTOP` o `MOBILE`. Determina si una desconexión puede contar como abandono (§3.4, §5.3). |
| **Período de gracia** | `gracePeriod` | En escritorio, tiempo que se espera a que vuelva un desconectado antes de considerarlo ido: **60 s**. |
| **Retención móvil** | `mobileRetention` | En móvil, tiempo que se conserva a un desconectado antes de retirarlo por inactividad: **2 h**. |
| **Expulsión** | `kick` | Retiro de un participante por decisión del anfitrión. |
| **Sala cerrada a nuevas entradas** | `joinsLocked` | Estado en el que la sala no admite identidades nuevas; quienes ya tienen su token pueden volver. |

### 3.2 Entidades y value objects

```mermaid
classDiagram
    class Room {
      RoomId id
      RoomCode code
      RoomSettings settings
      ParticipantId hostId
      Map~ParticipantId,Participant~ participants
      boolean joinsLocked
      RoomMode mode
      GoalBook goals
      Streak streak
      RoomLifecycle lifecycle
      long version
      Instant createdAt
      +join(newParticipant, now) List~RoomEvent~
      +handle(command, actor, now) List~RoomEvent~
      +advanceIfDue(now) List~RoomEvent~
      +nextDeadline() Optional~Instant~
    }
    class Participant {
      ParticipantId id
      Nickname nickname
      ClientKind clientKind
      Presence presence
      TokenHash tokenHash
      boolean tokenRevoked
      Instant joinedAt
    }
    class Presence {
      <<sealed>>
      Connected
      Disconnected(since, clientKind)
      Left(at, LeaveReason)
    }
    class RoomMode {
      <<sealed interface>>
      +handle(cmd, ctx) List~DomainEvent~
      +advanceIfDue(now) List~DomainEvent~
      +nextDeadline() Optional~Instant~
      +onPresenceChanged(p, ctx) ModeOutcome
      +onParticipantRemoved(p, reason, ctx) ModeOutcome
      +goalPolicy() GoalPolicy
      +abandonmentPolicy() AbandonmentPolicy
    }
    class SynchronousMode {
      PhaseTimer timer
      Set~ParticipantId~ committed
      Block currentBlock
    }
    class PhaseTimer {
      PhasePlan plan
      TimerState state
      long phaseSeq
      +start(now) / pause(now) / resume(now) / skip(now, expectedPhaseSeq) / stop(now) / reset(now)
      +advanceIfDue(now)
      +changePlan(plan)
    }
    class TimerState {
      <<sealed>>
      Idle
      Running(phase, cycle, startedAt, endsAt)
      Paused(phase, cycle, remaining)
      Finished
    }
    Room "1" *-- "1..16" Participant
    Room "1" *-- "1" RoomMode
    RoomMode <|.. SynchronousMode
    SynchronousMode *-- PhaseTimer
    PhaseTimer *-- TimerState
    Participant *-- Presence
```

El rol (`HOST` o `MEMBER`) no se guarda en `Participant`: la sala lo deriva de `hostId`, así siempre hay exactamente un anfitrión. Los métodos de `Room` y `RoomMode` del diagrama son los de la fase 1; la fase 2 suma los de presencia, expulsión y metas.

`LeaveReason` ∈ `LEFT` (salida explícita), `DISCONNECT_TIMEOUT` (escritorio, venció la gracia), `INACTIVE_TIMEOUT` (móvil, venció la retención), `KICKED`. El modelo conserva a los participantes retirados mientras viva la sala (para el reingreso con token y la reserva de apodos), pero solo los no retirados cuentan para la capacidad y aparecen en el snapshot.

**Value objects (inmutables, validados en construcción):**

| VO | Reglas |
|---|---|
| `RoomId` | UUID v4 en su forma canónica de 36 caracteres. Identificador interno, aparece en destinos STOMP. |
| `RoomCode` | 6 caracteres del alfabeto Crockford Base32 sin `I L O U` (32⁶ ≈ 1.07·10⁹ combinaciones). Sin distinción de mayúsculas; se normaliza a mayúsculas. Al leer un código escrito por una persona se ignoran los espacios alrededor y se decodifican las letras parecidas como en Crockford Base32: `O` es `0`, e `I` y `L` son `1`; la `U` se rechaza. Se genera con un generador aleatorio criptográficamente seguro. Único entre las salas vivas. |
| `ParticipantId` | UUID v4 en su forma canónica de 36 caracteres. |
| `Nickname` | De 1 a 24 caracteres (code points) tras trim y normalización Unicode NFC; sin caracteres de control, separadores de línea ni controles bidireccionales (por ejemplo, U+202E), que harían que un apodo se viera invertido o rompiera la UI. **Reservado por su registro mientras viva la sala**: es único entre todos los participantes que pasaron por ella, sean activos, retirados o expulsados. Así, quien vuelve con su token siempre recupera su apodo, y el de un expulsado nunca se reutiliza. Clave de comparación (`NicknameKey`): NFC + `toLowerCase(Locale.ROOT)`. |
| `ClientKind` | `DESKTOP` o `MOBILE`. Lo declara el cliente en cada `CONNECT` (§5.3). |
| `RoomSettings` | `planningMs` ∈ {`0`, `30000`, `60000`, `90000`} (`0` = sin micro-meta: se omite `PLANNING`), `focusMs` ∈ [5 min, 90 min], `shortBreakMs` ∈ [1 min, 30 min], `longBreakMs` ∈ [5 min, 60 min], `longBreakEvery` ∈ [2, 8], `targetCycles` ∈ {null, 1..24}, `strict: boolean`, `externalLink: ExternalLink?`. Por defecto: 60 s / 25 min / 5 min / 15 min / 4 / null / estricto apagado / sin link. En los perfiles `dev`, `test` y `e2e` se aceptan duraciones de foco y recreo en segundos (flag `pomobros.timer.allow-short-durations`): el mínimo baja a 1 s y los máximos no cambian; `planningMs` mantiene sus cuatro valores. Los mínimos los aplica `DurationLimits` según el perfil; el resto de las reglas, el propio `RoomSettings`. El formulario de la web ofrece fracciones de minuto en desarrollo y en el build de los E2E (`vite build --mode e2e`). |
| `ExternalLink` | URL absoluta según RFC 3986; esquema **`https`** exclusivamente; host obligatorio; **sin userinfo** (`https://discord.com@evil.example` se rechaza); sin caracteres de control ni espacios; máximo 2048 caracteres; el host IDN se normaliza a Punycode (ACE) para guardarlo y mostrarlo, lo que evita confusiones con caracteres parecidos (homógrafos). Se guarda normalizada: esquema y host en minúsculas, el puerto 443 se omite, y los caracteres no ASCII de ruta, query y fragmento se codifican con `%`. También se rechazan los caracteres de formato invisibles (por ejemplo, U+200B o U+202E). Expone `displayHost()` (host en ACE, sin `www.`). No se verifica que el destino exista. |
| `PhasePlan` | Se construye a partir de `RoomSettings`: dado el ciclo y la fase actual, devuelve la fase siguiente y su duración, o nada si el reloj tiene que terminar. Omite `PLANNING` si `planningMs = 0`. Solo valida que el plan sea coherente (duraciones positivas en milisegundos enteros, `longBreakEvery ≥ 1`, `targetCycles ≥ 1`); los rangos de producto los valida `RoomSettings`. |
| `Goal` | `participantId`, `cycle`, `text` (de 1 a 140 caracteres), `result: ACHIEVED | NOT_ACHIEVED | null`. |
| `TokenHash` | SHA-256 del token de reconexión (sus bytes UTF-8), en 64 caracteres hexadecimales en minúscula. El token en claro nunca se guarda; la sala encuentra al participante por el hash del token que presenta. |

**Constantes de dominio** (configurables en `application.yml`, no por sala): `capacity = 16`, `gracePeriod = 60 s`, `mobileRetention = 2 h`, `emptyRoomTtl = 15 min`, `roomHardTtl = 12 h`. La aplicación se las pasa a cada sala al crearla como `RoomRules` (en la fase 1, solo `capacity`).

### 3.3 Máquina de estados del reloj (`PhaseTimer`)

El estado del reloj es el producto de un **estado de ejecución** (`Idle`, `Running`, `Paused`, `Finished`) y, cuando corresponde, una **fase** con su ciclo. Se modela como un tipo sellado: `Running` y `Paused` llevan fase y ciclo; `Idle` y `Finished` no. Sea `P` la condición "la sala tiene micro-meta" (`planningMs > 0`).

```mermaid
stateDiagram-v2
    [*] --> Idle

    Idle --> Planning: start [P]
    Idle --> Focus: start [¬P]

    state Running {
        Planning --> Focus: vence plazo / skip
        Focus --> ShortBreak: vence plazo o skip* [ciclo % longBreakEvery ≠ 0]
        Focus --> LongBreak: vence plazo o skip* [ciclo % longBreakEvery = 0]
        ShortBreak --> Planning: vence plazo / skip [P] (ciclo + 1)
        ShortBreak --> Focus: vence plazo / skip [¬P] (ciclo + 1)
        LongBreak --> Planning: vence plazo / skip [P] (ciclo + 1)
        LongBreak --> Focus: vence plazo / skip [¬P] (ciclo + 1)
    }

    ShortBreak --> Finished: vence plazo / skip [ciclo = targetCycles]
    LongBreak --> Finished: vence plazo / skip [ciclo = targetCycles]

    Running --> Paused: pause [¬(estricto ∧ Focus)]
    Paused --> Running: resume (endsAt = now + remaining)

    Running --> Idle: stop (anfitrión)
    Paused --> Idle: stop (anfitrión)
    Finished --> Idle: reset (anfitrión)
```
`skip*` en `Focus` solo se permite si la sala no es estricta.

**Tabla de transiciones** (todas las de comando requieren rol `HOST`; las de plazo las dispara el servidor):

| Desde | Evento | Guarda | Hacia | Efectos |
|---|---|---|---|---|
| `Idle` | `start` | `P` | `Running(PLANNING, 1)` | `startedAt = now`, `endsAt = now + planningMs`; `phaseSeq++` |
| `Idle` | `start` | `¬P` | `Running(FOCUS, 1)` | ídem con `focusMs`; se congela el conjunto de **comprometidos**; `currentBlock = IN_PROGRESS` |
| `Running(PLANNING, n)` | vence plazo o `skip` | — | `Running(FOCUS, n)` | se congela el conjunto de **comprometidos**; `currentBlock = IN_PROGRESS` |
| `Running(FOCUS, n)` | vence plazo | — | `Running(SHORT_BREAK or LONG_BREAK, n)` | si el bloque no está `BROKEN` → `COMPLETED`, `streak.current++`, se actualiza `best` |
| `Running(FOCUS, n)` | `skip` | `¬strict` | `Running(SHORT_BREAK or LONG_BREAK, n)` | bloque `SKIPPED`: la racha **no suma ni se corta** |
| `Running(FOCUS, n)` | `skip` o `pause` | `strict` | — | se rechaza: `NOT_ALLOWED_IN_STRICT_FOCUS` |
| `Running(*_BREAK, n)` | vence plazo o `skip` | `n < targetCycles` o sin target, `P` | `Running(PLANNING, n+1)` | — |
| `Running(*_BREAK, n)` | vence plazo o `skip` | `n < targetCycles` o sin target, `¬P` | `Running(FOCUS, n+1)` | se congelan los comprometidos |
| `Running(*_BREAK, n)` | vence plazo o `skip` | `n = targetCycles` | `Finished` | el skip del último recreo termina la sesión igual que su plazo |
| `Running(p, n)` | `pause` | no es (`strict` ∧ `p = FOCUS`) | `Paused(p, n, remaining = endsAt − now)` | se cancela el plazo programado |
| `Paused(p, n, r)` | `resume` | — | `Running(p, n)` | `startedAt = now`, `endsAt = now + r` (la duración restante se conserva) |
| `Running` o `Paused` | `stop` | — | `Idle` | si `strict` y la fase es `FOCUS` → abandono del anfitrión (Dominó). El ciclo vuelve a 1; **la racha se conserva** (salvo el Dominó) |
| `Finished` | `reset` | — | `Idle` | — |
| cualquiera | comando no listado | — | — | se rechaza: `INVALID_TRANSITION` |

**Invariantes** (verificadas con tests basados en propiedades, §7):
1. `version` de la sala es estrictamente creciente; cada cambio de estado observable la incrementa en 1. Una sala recién creada tiene `version = 0` (crearla no emite eventos) y su primer evento lleva la 1.
2. En `Running`: `endsAt > startedAt` y `endsAt − startedAt ≤ duración de la fase`.
3. `phaseSeq` aumenta en 1 con cada cambio de estado del reloj: transición de fase, pausa, reanudación, stop y reset. Un plazo programado con un `phaseSeq` viejo es inofensivo.
4. `streak.current ≥ 0`, `streak.best ≥ streak.current`.
5. Siempre hay un anfitrión mientras haya al menos un participante no retirado.
6. La fase siguiente empieza en el `endsAt` de la anterior, no en el instante en que corrió el job, para que el desfase no se acumule (§5.2).
7. Si `planningMs = 0`, el reloj nunca está en `PLANNING`.
8. Participantes no retirados ≤ 16.
9. Un participante con `tokenRevoked` nunca vuelve a `Connected`.
10. Mientras `joinsLocked = true`, no se agrega ninguna identidad nueva a `participants`.

**Contrato de `PhaseTimer`** (`room/domain/timer`):
- **No conoce el modo estricto.** El rechazo `NOT_ALLOWED_IN_STRICT_FOCUS`, el Dominó al hacer `stop` en un foco estricto, los bloques y la racha son reglas de `SynchronousMode`, que consulta el estado del reloj antes de llamarlo. Así el mismo `PhaseTimer` sirve para otros modos (§3.6).
- **Primero el catch-up, después el comando.** Ningún comando corre con un plazo vencido sin procesar. Quien lo llama aplica antes `advanceIfDue(now)` y después el comando, que es atómico: si se rechaza, no cambia nada.
  - Por eso un `skip` con un `expectedPhaseSeq` de una fase que ya venció se rechaza con `STALE_PHASE`.
- **Cada cambio de estado devuelve una transición** con el estado anterior y el nuevo, la causa (`START`, `DEADLINE`, `SKIP`, `PAUSE`, `RESUME`, `STOP`, `RESET`), el instante y el `phaseSeq` resultante. El catch-up devuelve todas las transiciones en orden, para que el modo aplique sus reglas a cada una (por ejemplo, un foco completado en el medio), aunque emita un único `PHASE_CHANGED` con el estado final.
- **Tope del catch-up:** 1000 transiciones por llamada. La llamada siguiente sigue desde donde quedó, y cada fase empieza igual en el `endsAt` de la anterior.
- **Precisión de milisegundos:** los instantes se truncan a milisegundos, la precisión del protocolo.
- **Reloj que retrocede:** en una fase en curso, `now` nunca se toma como anterior a su `startedAt`, así ninguna fase dura más de lo planeado.
- **Cambio de plan:** solo con el reloj en `Idle`; si no, se rechaza con `TIMER_MUST_BE_IDLE`. No cambia el `phaseSeq`.

**Contrato de `Room`** (`room/domain`):
- **Primero el catch-up, también en la sala.** Antes de cualquier mutación en `now` (comando, unión), quien la llama aplica `room.advanceIfDue(now)`; una mutación con algo vencido sin procesar falla con `IllegalStateException`. Los eventos del catch-up se publican aunque el comando que sigue se rechace.
- **Atómica:** una llamada rechazada lanza `DomainException` y no cambia nada (ni la `version`).
- **Orden de los rechazos de un comando:** primero el rol (`NOT_HOST`), después las reglas del modo. En el modo sincrónico, un `skip` con un `expectedPhaseSeq` viejo se rechaza con `STALE_PHASE` antes que con `NOT_ALLOWED_IN_STRICT_FOCUS`: el anfitrión quería saltar una fase que ya terminó, no el foco en curso.
- **Un evento por llamada al reloj:** cada comando de reloj emite un evento, y el catch-up emite uno solo con el estado final, aunque haya cruzado varias fases (§5.2). Si el reloj termina, por plazo o por `skip` del último recreo, el evento es `TIMER_FINISHED` en lugar de `PHASE_CHANGED`.
- **Unirse:** `ROOM_FULL` se informa antes que `NICKNAME_TAKEN` (§4.2).

### 3.4 Reglas del modo sincrónico

**Comprometidos y Efecto Dominó** (solo si `settings.strict = true`)
- `committed(N)` = participantes con presencia `Connected` en el instante en que empieza `FOCUS(N)`. Quien entra durante el foco N **no** queda comprometido con ese bloque.
- Un participante `p ∈ committed(N)` **abandona** el bloque N según esta tabla:

| Causa | Escritorio | Móvil |
|---|---|---|
| (a) `leave` durante `FOCUS(N)` | Dominó | Dominó |
| (b) se desconecta durante `FOCUS(N)` y no vuelve antes de `disconnectedAt + 60 s` | Dominó (se evalúa al vencer la gracia, aunque el foco ya haya terminado) | **Nunca** |
| (c) es el anfitrión y ejecuta `stop` durante `FOCUS(N)` | Dominó | Dominó |
| (d) lo expulsan durante `FOCUS(N)` | No, salvo la excepción anti-trampa de abajo | No |

- El caso (b) se resuelve con el `ClientKind` de la **conexión que se cortó**. Como el efecto es poner la racha en 0, el orden no altera el resultado: si el bloque ya se había contado como completado cuando vence la gracia, la racha igual vuelve a 0.
- Efecto: bloque N → `BROKEN`, `streak.current = 0`, evento `DOMINO_TRIGGERED` (uno por cada abandono, **con el apodo** y el motivo).
- Sin modo estricto: no hay Dominó. La racha suma con cada foco completado; `skip` no suma; `stop` la conserva.

**Presencia y retiro según tipo de cliente**

| Situación | Escritorio | Móvil |
|---|---|---|
| Se desconecta | `Disconnected`; se programa la gracia (60 s) | `Disconnected`; se programa la retención (2 h) |
| Vuelve antes del vencimiento | `Connected`, sin consecuencias | `Connected`, sin consecuencias |
| Vence el plazo | `Left(DISCONNECT_TIMEOUT)` + Dominó si correspondía | `Left(INACTIVE_TIMEOUT)`, nunca Dominó |
| Vuelve después del vencimiento (con token válido) | Vuelve como `MEMBER` con el mismo apodo, si hay lugar, aunque la sala esté cerrada a nuevas entradas | Ídem |

Mientras está `Disconnected`, el participante ocupa lugar en la capacidad. Su apodo queda reservado tanto en ese estado como después de retirarse.

**Reingreso de un retirado** (`LEFT`, `DISCONNECT_TIMEOUT` o `INACTIVE_TIMEOUT`): con su token y vía `CONNECT`, nunca por `POST /participants`. Vuelve como `MEMBER` (aunque haya sido anfitrión), con el mismo `participantId` y el mismo apodo, y se emite `PARTICIPANT_JOINED`. No entra en los comprometidos del foco en curso; queda comprometido desde el próximo foco, como cualquier participante conectado. Solo depende de que haya lugar: **el cierre a nuevas entradas no lo impide**.

**Anfitrión**
- `leave` del anfitrión → el rol pasa de inmediato al participante `Connected` con `joinedAt` más antiguo.
- Anfitrión desconectado → el rol pasa a los **60 s, sea cual sea su tipo de cliente**: el control de la sala no puede quedar bloqueado en un teléfono con la pantalla apagada.
- **El rol queda en quien lo recibió.** Si el anfitrión original vuelve después del traspaso (dentro de su retención o reingresando con su token), vuelve como `MEMBER`. No hay devolución automática.
- Si no hay nadie conectado, `hostId` no cambia; el primero en conectarse asume el rol si el anfitrión sigue ausente.
- El anfitrión nuevo hereda el control completo: reloj, configuración, expulsión, cierre a nuevas entradas y cierre de la sala.

**Expulsión (`participant.kick`)**
- Solo el anfitrión; no puede expulsarse a sí mismo. Se puede expulsar a participantes conectados o desconectados, en cualquier fase (también durante un foco estricto).
- Efectos: `Left(KICKED)`; el token se **revoca** (su `CONNECT` se rechaza con `KICKED`); las sesiones abiertas reciben `KICKED` por su cola privada y se cierran; el apodo sigue reservado por su registro revocado mientras viva la sala (un intento de unirse con ese apodo devuelve `409 NICKNAME_TAKEN`, sin revelar la expulsión); se retira de `committed`; sus metas dejan de mostrarse; se cancelan su gracia o retención pendientes; se libera su lugar.
- **¿Vuelve a entrar?** Con su token o su apodo, no. Con otro apodo, técnicamente sí: sin cuentas no hay forma de identificar a la persona. Para impedirlo, el anfitrión puede **cerrar la sala a nuevas entradas** (abajo).
- **¿Dispara el Dominó?** **No** como regla general: es una decisión de moderación y no debe castigar al grupo. **Excepción anti-trampa:** si el expulsado es un comprometido de escritorio que estaba `Disconnected` durante el foco al que se comprometió (es decir, con un abandono pendiente de evaluar), la expulsión **resuelve ese abandono en el acto** → Dominó con motivo `KICKED_WHILE_PENDING`. Así se evita expulsar a alguien que se fue para "salvar" la racha.

**Cierre de la sala a nuevas entradas (`room.lock` / `room.unlock`)**
- Solo el anfitrión, en cualquier momento y en cualquier fase. Las salas se crean abiertas (`joinsLocked = false`); no se puede crear una sala ya cerrada.
- Los comandos son **idempotentes**: cerrar una sala ya cerrada (o abrir una abierta) se acepta sin cambiar el estado, sin evento y sin incrementar `version`.
- Cada cambio efectivo emite `ROOM_LOCK_CHANGED` para todos.
- **Con la sala cerrada:**
  - `POST /api/rooms/{code}/participants` (identidad nueva) se rechaza con **`423 ROOM_LOCKED`**, antes de validar el apodo y la capacidad.
  - La vista previa (`GET /api/rooms/{code}`) informa `joinsLocked: true`, así la UI muestra "Sala cerrada a nuevas entradas" sin pedir el apodo.
  - **Sí pueden volver**, con su token y sin pasar por `POST /participants`, los participantes `Connected` o `Disconnected` (reconexión) y **todos** los retirados no expulsados: por salida explícita (`LEFT`), por gracia (`DISCONNECT_TIMEOUT`) o por retención (`INACTIVE_TIMEOUT`), si hay lugar. No son entradas nuevas: son personas que ya estaban en la sala. Así, una notebook que se suspendió más de 60 s no deja a su dueño afuera, y quien tocó "Salir" por error puede volver.
  - **Solo se bloquean** las identidades nuevas (`423 ROOM_LOCKED`) y los expulsados (token revocado, `KICKED`).
- El estado persiste a través de los traspasos de anfitrión: el anfitrión nuevo lo hereda y puede reabrir la sala.
- Es independiente de la capacidad (16) y del ciclo de vida: una sala cerrada y vacía expira igual a los 15 min.
- UI: interruptor en el menú del anfitrión ("Cerrar la sala a nuevas entradas" / "Abrir la sala"), una insignia visible para todos mientras la sala está cerrada, y una pantalla específica en el lobby para quien intenta entrar.

**Micro-metas** (`GoalPolicy` del modo sincrónico)
- Si `planningMs = 0`: no hay metas; `goal.set` y `goal.result` se rechazan con `GOALS_DISABLED`.
- `goal.set` se acepta solo en `Running(PLANNING, n)` y escribe la meta del ciclo `n`; se puede editar hasta que empiece el foco.
- `goal.result` se acepta en `Running(SHORT_BREAK | LONG_BREAK, n)` y en `Running(PLANNING, n+1)` para la meta del ciclo `n`. Solo sobre la meta propia.
- Quien entra tarde no puede fijar meta para el bloque en curso.

**Link externo**
- Lo fija o lo borra el anfitrión en cualquier momento (`settings.update`); se valida como `ExternalLink` (§3.2).
- Es la única vía de comunicación del MVP (no hay chat de texto).

**Ciclo de vida de la sala**
- `ACTIVE` → `CLOSED` cuando el anfitrión ejecuta `room.close`, cuando pasan **15 min sin participantes no retirados** o cuando se alcanza el TTL duro de **12 h**.
- Así, una sala donde todos bloquearon el teléfono durante un foco largo sigue viva: sus participantes móviles están `Disconnected` (en retención), no retirados.
- Al cerrarse: evento `ROOM_CLOSED`, se desconectan las sesiones y la sala sale del repositorio.

### 3.5 Eventos de dominio

`DomainEvent` es un tipo sellado; cada evento lleva la `version` de la sala tras aplicarlo. La infraestructura los traduce a mensajes STOMP (§4.6). Lista del MVP: `ParticipantJoined`, `ParticipantPresenceChanged`, `ParticipantLeft`, `ParticipantKicked`, `HostChanged`, `RoomLockChanged`, `SettingsUpdated`, `PhaseChanged`, `TimerPaused`, `TimerResumed`, `TimerStopped`, `TimerFinished`, `TimerReset`, `GoalUpdated`, `GoalResultReported`, `StreakUpdated`, `DominoTriggered`, `RoomClosed`.

### 3.6 Extensión a modos no sincrónicos

El diseño separa **qué es común a toda sala** de **cómo cada modo estructura el tiempo**:

| Común (en `Room`) | Variable (en `RoomMode`) |
|---|---|
| Participantes, presencia, anfitrión, expulsión, cierre a nuevas entradas | Cuántos relojes hay y de quién es cada uno |
| Link externo | `GoalPolicy`: cuándo se escriben y se evalúan las metas |
| Almacenamiento de metas (`GoalBook`) | `AbandonmentPolicy`: qué cuenta como abandono y con qué consecuencia |
| Racha (`Streak`) | `StreakPolicy`: qué hace sumar o cortar la racha |
| Versionado y ciclo de vida | Comandos y eventos propios del modo |

`RoomMode` es una **interfaz sellada** (`sealed interface RoomMode permits SynchronousMode, …`). `Room.handle(...)` resuelve los comandos comunes (unirse, salir, expulsar, cerrar o abrir la sala, configuración general) y delega en el modo los comandos de tiempo, consultando sus políticas. `PhaseTimer` no depende del modo: es la pieza reutilizable. La `AbandonmentPolicy` recibe el `ClientKind`, así cada modo decide si la distinción escritorio/móvil le importa.

**Ejemplos de modos futuros:**
- **Modo cooperativo**: cada participante corre **su propio** `PhaseTimer` (`Map<ParticipantId, PhaseTimer>`) con su ritmo; la sala tiene un **objetivo compartido** (por ejemplo, "40 pomodoros entre todos"). El abandono no rompe la racha de nadie (`AbandonmentPolicy.NONE`); la racha es de aportes al objetivo. Si el objetivo abarca días, requiere persistencia.
- **Modo biblioteca** (asíncrono, presencia): relojes individuales visibles para todos, sin objetivo común; la sala aporta presencia social ("estamos 5 estudiando ahora").

**Qué ya contempla el contrato para no romperlo después:**
- El snapshot incluye `mode` y un bloque `modeState` discriminado por `mode`.
- Todo reloj en el protocolo lleva `scope` (`{"kind":"ROOM"}` en el MVP; `{"kind":"PARTICIPANT","participantId":…}` en modos futuros).
- Los comandos de reloj son genéricos (`timer.start`, etc.). Los comandos exclusivos de un modo usan el prefijo `mode.<modo>.<acción>`.

Sumar un modo implica: una nueva clase en `RoomMode`, sus políticas, sus esquemas en `packages/protocol` y su UI. Gracias a la interfaz sellada, el compilador marca cada `switch` que hay que actualizar.

---

## 4. Contrato HTTP y WebSocket (STOMP)

### 4.1 Principios

- **HTTP para el arranque** (crear, consultar, unirse y salir por beacon) y **STOMP para el tiempo real**.
- **Todo en inglés**: nombres de eventos, comandos, campos, enums y códigos de error. Los campos de texto que genera el servidor (`title` y `detail` en Problem Details, `message` en `COMMAND_REJECTED`) están en inglés, son para desarrolladores y **la UI no los muestra**: la UI traduce el `code` estable con su catálogo i18n (`errors.<CODE>`). El servidor nunca produce texto destinado al usuario final; el único texto libre que viaja es el que escriben los participantes (apodos y metas).
- Las marcas de tiempo son **epoch en milisegundos** (`…Ms`, int64), porque se usan para cálculos de reloj. Las duraciones también van en milisegundos.
- La fuente de verdad son los esquemas de `packages/protocol/schemas/`.
- **El esquema v1 crece por fases.** Describe lo que el servidor implementa: en la fase 1, el envelope, la API HTTP (crear, vista previa y unirse), los comandos `timer.*`, `time.ping` y `state.sync`, y los mensajes `ROOM_SNAPSHOT`, `PHASE_CHANGED`, `TIMER_*`, `PARTICIPANT_JOINED`, `COMMAND_REJECTED` y `TIME_PONG`. La fase 2 lo amplía **sin romper**: suma comandos y mensajes, y campos a lo que manda el servidor (presencia y `clientKind` de los participantes, `committed` y `previousBlock`, `lifecycle`, `joinsLocked`, racha y metas). Agregar campos a un mensaje del servidor no rompe a los clientes, que no validan contra el esquema en tiempo de ejecución.
- Los ejemplos de esta sección muestran el contrato completo del MVP. Los de `packages/protocol/examples/` son los de la fase actual: en la fase 1 no tienen los campos de la fase 2.
- Versión de protocolo: `1`. El cliente la envía en el `CONNECT`; si el servidor no la soporta, rechaza la conexión con `UNSUPPORTED_PROTOCOL_VERSION`.

### 4.2 API HTTP

Base `/api`. Los errores usan **RFC 9457 Problem Details** (`application/problem+json`) con un campo `code` estable. Los errores de validación del dominio indican el campo con el nombre de §3.2 (por ejemplo, `focusMs`); el adaptador lo convierte en la ruta del request (`settings.focusMs`) para armar `errors`.

| Método y ruta | Uso | Respuestas |
|---|---|---|
| `POST /api/rooms` | Crear sala y unirse como anfitrión | `201`, `400 VALIDATION_FAILED` (incluye `INVALID_EXTERNAL_LINK`), `429` |
| `GET /api/rooms/{code}` | Vista previa antes de unirse | `200`, `404` |
| `POST /api/rooms/{code}/participants` | Unirse con apodo | `201`, `404`, `423 ROOM_LOCKED`, `409 NICKNAME_TAKEN`, `409 ROOM_FULL`, `429` |
| `POST /api/rooms/{roomId}/leave` | Salida explícita por `navigator.sendBeacon` (token en el body) | `204` |

`POST /api/rooms/{code}/participants` responde `201` con el mismo cuerpo que `POST /api/rooms` (`roomId`, `code`, `joinUrl` y `participant`), y emite `PARTICIPANT_JOINED` para los que ya están en la sala.

Al unirse, las condiciones se verifican en este orden: `423 ROOM_LOCKED`, `409 ROOM_FULL` y `409 NICKNAME_TAKEN`. Si la sala está llena, cambiar el apodo no ayudaría, así que se informa primero la falta de lugar.

- Los `201` llevan `Location: /api/rooms/{code}`. `joinUrl` es `pomobros.public-url` + `/r/{code}` (`http://localhost:8080` por defecto; `http://localhost:5173` en el perfil `dev`). `GET /r/{code}`, fuera de `/api`, devuelve la SPA: el servidor lo reenvía a `index.html` y el router de la web muestra la sala. Así un link compartido funciona con el jar único.
- El `{code}` de la ruta se acepta como lo escribe la gente (§3.2: minúsculas, espacios alrededor, `O`, `I` y `L`). Un código con formato inválido responde `404 ROOM_NOT_FOUND`, igual que uno inexistente: para el lobby es el mismo caso.
- **Todo error lleva `code`**, también los que responde Spring MVC por su cuenta: un método o un tipo de contenido no soportados, o una ruta que no existe, responden su propio status (`405`, `415`, `404`…) con `BAD_REQUEST`; una falla inesperada responde `500 INTERNAL_ERROR`, sin detalles (van al log). Un código de dominio que la API HTTP no usa (por ejemplo, `NOT_HOST`) también es un `500`: sería un bug.
- El body se lee con reglas estrictas, como el esquema: una propiedad desconocida, un valor de otro tipo (un número entre comillas, un decimal en un entero, un número o booleano en un texto) o un JSON mal formado responden `400 VALIDATION_FAILED`. Si el error tiene un campo, `errors` lo indica con su ruta (`settings.focusMs`).

```http
POST /api/rooms
Content-Type: application/json

{
  "nickname": "Ana",
  "settings": { "planningMs": 60000, "focusMs": 1500000, "strict": true,
                "externalLink": "https://discord.gg/abc123" }
}
```
```json
{
  "roomId": "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77",
  "code": "K7M2QX",
  "joinUrl": "https://pomobros.app/r/K7M2QX",
  "participant": {
    "participantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60",
    "reconnectToken": "pbt_q8VZ0m3xJ5b6sR2kT9wY1nC4eH7aL0dF2gU5iO8pQ3s"
  }
}
```

```http
GET /api/rooms/K7M2QX
```
```json
{
  "roomId": "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77",
  "code": "K7M2QX",
  "mode": "SYNCHRONOUS",
  "participantCount": 3,
  "capacity": 16,
  "phase": "FOCUS",
  "strict": true,
  "goalsEnabled": true,
  "joinsLocked": false
}
```

```json
{
  "type": "https://pomobros.app/problems/nickname-taken",
  "title": "Nickname already in use in this room",
  "status": 409,
  "code": "NICKNAME_TAKEN"
}
```
```json
{
  "type": "https://pomobros.app/problems/room-locked",
  "title": "Room is closed to new participants",
  "status": 423,
  "code": "ROOM_LOCKED"
}
```
```json
{
  "type": "https://pomobros.app/problems/validation-failed",
  "title": "Validation failed",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "errors": [ { "field": "settings.externalLink", "code": "INVALID_EXTERNAL_LINK",
                "detail": "Only absolute https URLs without credentials are accepted" } ]
}
```

### 4.3 Conexión STOMP

| Aspecto | Valor |
|---|---|
| Endpoint | `wss://<host>/ws` (WebSocket nativo, sin SockJS) |
| Headers del `CONNECT` | `accept-version:1.2`, `heart-beat:10000,10000`, `x-pomobros-room-id:<roomId>`, `x-pomobros-token:<reconnectToken>`, `x-pomobros-protocol:1`, `x-pomobros-client-kind:DESKTOP\|MOBILE` (este último desde la fase 2) |
| Autenticación | Un `ChannelInterceptor` valida el `CONNECT`: `x-pomobros-protocol` distinto de `1` o ausente → `UNSUPPORTED_PROTOCOL_VERSION`; `x-pomobros-room-id` ausente, con formato inválido o de una sala que no existe → `ROOM_NOT_FOUND`; luego el token, que se busca solo entre los participantes de esa sala (ausente o inexistente → `INVALID_TOKEN`; revocado → `KICKED`; sala inexistente → `ROOM_NOT_FOUND`; sala llena al reingresar un retirado → `ROOM_FULL`). El `CONNECT` **no consulta `joinsLocked`**: un token válido y no revocado identifica a alguien que ya estaba en la sala. El bloqueo de identidades nuevas ocurre solo en `POST /api/rooms/{code}/participants`. El interceptor asocia un `Principal` (`roomId` + `participantId`) a la sesión y registra el `clientKind` de esa conexión. Un `clientKind` ausente o inválido se toma como `DESKTOP` y se registra en el log |
| Autorización | En cada `SEND` y `SUBSCRIBE` se verifica que el destino sea uno de §4.3 y §4.5 y que su `{roomId}` coincida con el del `Principal`; si no, `FORBIDDEN_DESTINATION` |
| Rechazos | Un frame rechazado no se procesa. El cliente recibe un frame `ERROR` cuyo header `message` es el código (`INVALID_TOKEN`, `FORBIDDEN_DESTINATION`…), con un detalle en inglés en el body (`text/plain`), y el servidor cierra la sesión. El interceptor manda el `ERROR` en lugar de lanzar una excepción: con `preserveReceiveOrder`, Spring encola los frames entrantes y solo registra en el log lo que lanza un interceptor, así que el cliente nunca se enteraría |
| Orígenes | `pomobros.allowed-origins` (patrones). Vacío por defecto: solo el mismo origen ([ADR 0015](docs/adr/0015-imagen-unica-mismo-origen.md)); el perfil `dev` permite `http://localhost:5173` |
| Prefijo de aplicación | `/app` |
| Broker | Simple broker en memoria: `/topic`, `/queue`; prefijo de usuario `/user` |
| Límites (fase 2) | `messageSizeLimit` 16 KiB, `sendBufferSizeLimit` 512 KiB, `sendTimeLimit` 10 s; rate limit de comandos: 20 cada 10 s por sesión (`RATE_LIMITED`) |
| Orden | `setPreservePublishOrder(true)` en el broker y `setPreserveReceiveOrder(true)` en el endpoint, para garantizar orden por sesión |
| Sesión duplicada (fase 2) | Un nuevo `CONNECT` con el mismo token reemplaza a la sesión anterior, que recibe `SESSION_REPLACED` y se cierra |

**Suscripciones del cliente** (en este orden, inmediatamente después del `CONNECTED`):

| Destino | Contenido |
|---|---|
| `/user/queue/rooms/{roomId}` | Mensajes privados: `ROOM_SNAPSHOT`, `COMMAND_REJECTED`, `TIME_PONG`, `SESSION_REPLACED`, `KICKED` |
| `/topic/rooms/{roomId}` | Eventos de sala para todos |

Al procesar la suscripción a `/topic/rooms/{roomId}`, el servidor envía automáticamente un `ROOM_SNAPSHOT` por la cola privada. Así el cliente nunca pierde eventos entre el snapshot y la suscripción: los eventos con `version ≤ snapshot.version` se descartan.

El snapshot se arma y se encola bajo el lock de la sala, una vez que el broker ya registró la suscripción. Por eso todo evento posterior al snapshot llega después de él y sin huecos. Un evento publicado mientras se registraba la suscripción puede llegar antes que el snapshot: ya está incluido en él (`version ≤ snapshot.version`) y el cliente lo descarta (§4.7).

### 4.4 Formato de los mensajes

**Envelope servidor → cliente** (en todos los mensajes):
```json
{
  "type": "PHASE_CHANGED",
  "roomId": "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77",
  "version": 58,
  "serverTimeMs": 1796396400004,
  "payload": { }
}
```
- `version`: versión de la sala tras el evento. Los mensajes privados que no cambian estado (`TIME_PONG`, `COMMAND_REJECTED`, `SESSION_REPLACED`, `KICKED`) llevan la versión actual sin incrementarla.
- `serverTimeMs`: instante de emisión. Es informativo; no se usa para calcular el offset (§5.1).

**Envelope cliente → servidor** (en todos los comandos):
```json
{ "commandId": "0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68", "payload": { } }
```
`commandId` (UUID v4 generado por el cliente, en minúsculas) sirve para correlacionar rechazos e ignorar reintentos duplicados: el servidor recuerda los últimos 256 por sesión, y un comando con un `commandId` ya visto en la sesión se ignora sin respuesta. Un comando sin `commandId` válido, o cuyo body no es JSON, se rechaza con `VALIDATION_FAILED` y `commandId: null`. El payload se lee con las mismas reglas estrictas que los requests (§4.2); un comando desconocido también es `VALIDATION_FAILED`.

### 4.5 Comandos cliente → servidor

Todos se envían a `/app/rooms/{roomId}/<comando>`.

| Comando | Quién | Payload | Errores posibles |
|---|---|---|---|
| `timer.start` | anfitrión | `{}` | `NOT_HOST`, `INVALID_TRANSITION` |
| `timer.pause` | anfitrión | `{}` | `NOT_HOST`, `INVALID_TRANSITION`, `NOT_ALLOWED_IN_STRICT_FOCUS` |
| `timer.resume` | anfitrión | `{}` | `NOT_HOST`, `INVALID_TRANSITION` |
| `timer.skip` | anfitrión | `{ "expectedPhaseSeq": 12 }` | `NOT_HOST`, `INVALID_TRANSITION`, `NOT_ALLOWED_IN_STRICT_FOCUS`, `STALE_PHASE` |
| `timer.stop` | anfitrión | `{}` | `NOT_HOST`, `INVALID_TRANSITION` |
| `timer.reset` | anfitrión | `{}` | `NOT_HOST`, `INVALID_TRANSITION` |
| `settings.update` | anfitrión | `{ "settings": { ...parcial } }` | `NOT_HOST`, `VALIDATION_FAILED` (incluye `INVALID_EXTERNAL_LINK`), `TIMER_MUST_BE_IDLE` (duraciones, `planningMs` y `strict` solo en `Idle`; `externalLink` en cualquier momento; `"externalLink": null` lo borra) |
| `participant.kick` | anfitrión | `{ "participantId": "b71e0c3d-2a4f-4b6e-8c9d-0e1f2a3b4c5d" }` | `NOT_HOST`, `CANNOT_KICK_SELF`, `PARTICIPANT_NOT_FOUND` |
| `room.lock` | anfitrión | `{}` | `NOT_HOST` (idempotente: sin efecto ni evento si ya estaba cerrada) |
| `room.unlock` | anfitrión | `{}` | `NOT_HOST` (idempotente: sin efecto ni evento si ya estaba abierta) |
| `goal.set` | cualquiera | `{ "cycle": 4, "text": "Finish exercise 3 of the problem set" }` | `GOALS_DISABLED`, `GOAL_WINDOW_CLOSED`, `VALIDATION_FAILED` |
| `goal.result` | cualquiera | `{ "cycle": 4, "result": "ACHIEVED" }` | `GOALS_DISABLED`, `GOAL_WINDOW_CLOSED`, `GOAL_NOT_FOUND` |
| `leave` | cualquiera | `{}` | — |
| `room.close` | anfitrión | `{}` | `NOT_HOST` |
| `time.ping` | cualquiera | `{ "pingId": 3 }` | — |
| `state.sync` | cualquiera | `{}` | — (responde con `ROOM_SNAPSHOT` privado) |

`expectedPhaseSeq` en `timer.skip` evita que un doble clic, o un clic que llega justo después de una transición automática, salte dos fases.

### 4.6 Eventos servidor → cliente

**`ROOM_SNAPSHOT`** (privado): estado completo. Se envía al suscribirse, ante `state.sync` y cuando el servidor detecta que hace falta resincronizar.
```json
{
  "type": "ROOM_SNAPSHOT",
  "roomId": "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77",
  "version": 57,
  "serverTimeMs": 1796396399870,
  "payload": {
    "code": "K7M2QX",
    "mode": "SYNCHRONOUS",
    "lifecycle": "ACTIVE",
    "capacity": 16,
    "joinsLocked": false,
    "settings": {
      "planningMs": 60000, "focusMs": 1500000, "shortBreakMs": 300000,
      "longBreakMs": 900000, "longBreakEvery": 4, "targetCycles": null,
      "strict": true,
      "externalLink": { "url": "https://discord.gg/abc123", "displayHost": "discord.gg" }
    },
    "you": { "participantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60" },
    "hostId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60",
    "participants": [
      { "participantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60", "nickname": "Ana",
        "role": "HOST", "clientKind": "DESKTOP", "presence": "CONNECTED",
        "joinedAtMs": 1796395800000 },
      { "participantId": "b71e0c3d-2a4f-4b6e-8c9d-0e1f2a3b4c5d", "nickname": "Tomi",
        "role": "MEMBER", "clientKind": "MOBILE", "presence": "DISCONNECTED",
        "joinedAtMs": 1796395860000, "disconnectedAtMs": 1796396390000,
        "removalAtMs": 1796403590000, "abandonCounts": false }
    ],
    "modeState": {
      "mode": "SYNCHRONOUS",
      "timer": {
        "scope": { "kind": "ROOM" },
        "status": "RUNNING",
        "phase": "PLANNING",
        "cycle": 4,
        "phaseSeq": 12,
        "startedAtMs": 1796396340000,
        "endsAtMs": 1796396400000,
        "durationMs": 60000,
        "remainingMs": null
      },
      "committed": [],
      "currentBlock": null
    },
    "streak": { "current": 3, "best": 3 },
    "goals": [
      { "participantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60", "cycle": 4,
        "text": "Finish exercise 3 of the problem set", "result": null }
    ]
  }
}
```
Se listan solo los participantes no retirados. Para un `DISCONNECTED`, `removalAtMs` es el vencimiento de la gracia (escritorio) o de la retención (móvil), y `abandonCounts` indica si su desconexión puede disparar el Dominó.

**`PHASE_CHANGED`**: cambio de fase, ya sea por vencimiento de plazo o por `start`/`skip`. Incluye el reloj completo y, si corresponde, el resultado del bloque que terminó.
```json
{
  "type": "PHASE_CHANGED",
  "roomId": "8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77",
  "version": 58,
  "serverTimeMs": 1796396400004,
  "payload": {
    "cause": "DEADLINE",
    "timer": {
      "scope": { "kind": "ROOM" },
      "status": "RUNNING", "phase": "FOCUS", "cycle": 4, "phaseSeq": 13,
      "startedAtMs": 1796396400000, "endsAtMs": 1796397900000,
      "durationMs": 1500000, "remainingMs": null
    },
    "committed": ["3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60"],
    "previousBlock": null
  }
}
```
`cause` ∈ `START | DEADLINE | SKIP`. Cuando termina un foco, `previousBlock = { "cycle": 4, "outcome": "COMPLETED" | "SKIPPED" | "BROKEN" }`. Nótese que `startedAtMs` es exactamente el `endsAtMs` de la fase anterior, aunque `serverTimeMs` sea unos milisegundos posterior.

**`TIMER_PAUSED` / `TIMER_RESUMED` / `TIMER_STOPPED` / `TIMER_FINISHED` / `TIMER_RESET`**: payload `{ "timer": { … } }` con el reloj resultante. En pausa: `status: "PAUSED"`, `endsAtMs: null`, `remainingMs: 734512`. `TIMER_FINISHED` se emite cuando termina el recreo del último ciclo, por su plazo o por `skip`, en lugar de `PHASE_CHANGED`. `TIMER_RESET` es el `reset` del anfitrión (`Finished` → `Idle`).

**`PARTICIPANT_JOINED`**: se emite cuando una identidad nueva se une por `POST /api/rooms/{code}/participants` y cuando un retirado reingresa con su token por `CONNECT` (§3.4).
```json
{ "type": "PARTICIPANT_JOINED", "version": 59, "...": "...",
  "payload": { "participant": { "participantId": "c0d1e2f3-4a5b-4c6d-8e7f-9a0b1c2d3e4f",
               "nickname": "Lu", "role": "MEMBER", "clientKind": "DESKTOP",
               "presence": "CONNECTED", "joinedAtMs": 1796396460000 } } }
```

**`PARTICIPANT_PRESENCE_CHANGED`**
```json
{ "type": "PARTICIPANT_PRESENCE_CHANGED", "version": 60, "...": "...",
  "payload": { "participantId": "c0d1e2f3-4a5b-4c6d-8e7f-9a0b1c2d3e4f",
               "presence": "DISCONNECTED", "clientKind": "DESKTOP",
               "atMs": 1796396500000, "removalAtMs": 1796396560000,
               "abandonCounts": true } }
```
Al reconectarse: `"presence": "CONNECTED"`, `removalAtMs: null`, `abandonCounts: null`. También se emite si cambia el `clientKind` de un participante conectado.

**`PARTICIPANT_LEFT`**: `{ "participantId": "…", "reason": "LEFT" | "DISCONNECT_TIMEOUT" | "INACTIVE_TIMEOUT" }`

**`PARTICIPANT_KICKED`** (para todos)
```json
{ "type": "PARTICIPANT_KICKED", "version": 62, "...": "...",
  "payload": { "participantId": "c0d1e2f3-4a5b-4c6d-8e7f-9a0b1c2d3e4f", "nickname": "Lu",
               "byParticipantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60" } }
```

**`HOST_CHANGED`**: `{ "previousHostId": "…", "newHostId": "…", "reason": "HOST_LEFT" | "HOST_TIMEOUT" }`. Cuando el anfitrión original vuelve, no se emite `HOST_CHANGED`: solo `PARTICIPANT_PRESENCE_CHANGED` (o `PARTICIPANT_JOINED` si reingresa tras haber sido retirado), con `role: "MEMBER"`.

**`ROOM_LOCK_CHANGED`**
```json
{ "type": "ROOM_LOCK_CHANGED", "version": 63, "...": "...",
  "payload": { "joinsLocked": true,
               "byParticipantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60" } }
```

**`SETTINGS_UPDATED`**: `{ "settings": { …completa, con externalLink normalizado… } }`

**`GOAL_UPDATED`**: `{ "participantId": "…", "cycle": 4, "text": "Finish exercise 3 of the problem set" }`

**`GOAL_RESULT_REPORTED`**: `{ "participantId": "…", "cycle": 4, "result": "ACHIEVED" }`

**`STREAK_UPDATED`**: `{ "current": 4, "best": 4, "cause": "BLOCK_COMPLETED" | "DOMINO" }`

**`DOMINO_TRIGGERED`**
```json
{ "type": "DOMINO_TRIGGERED", "version": 61, "...": "...",
  "payload": { "cycle": 4, "participantId": "c0d1e2f3-4a5b-4c6d-8e7f-9a0b1c2d3e4f",
               "nickname": "Lu", "reason": "DISCONNECT_TIMEOUT", "streakBefore": 3 } }
```
`reason` ∈ `LEFT | DISCONNECT_TIMEOUT | HOST_STOPPED | KICKED_WHILE_PENDING`. Siempre lo acompaña un `STREAK_UPDATED` con `current: 0`.

**`ROOM_CLOSED`**: `{ "reason": "HOST_CLOSED" | "EMPTY_TIMEOUT" | "TTL_EXPIRED" }`

**Mensajes privados:**
```json
{ "type": "TIME_PONG", "...": "...", "payload": { "pingId": 3, "serverTimeMs": 1796396401230 } }
```
```json
{ "type": "COMMAND_REJECTED", "...": "...",
  "payload": { "commandId": "0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68",
               "code": "NOT_ALLOWED_IN_STRICT_FOCUS",
               "message": "Pause and skip are not allowed during focus in strict mode" } }
```
En `COMMAND_REJECTED`, `commandId` es `null` si el servidor no pudo leer el cuerpo del comando.
```json
{ "type": "SESSION_REPLACED", "...": "...", "payload": {} }
```
```json
{ "type": "KICKED", "...": "...", "payload": { "byParticipantId": "3a9d7c52-0e64-4f0b-8f6a-1b2c3d4e5f60" } }
```

**Códigos de error** (catálogo estable, también en el esquema; cada uno tiene su clave `errors.<CODE>` en el catálogo i18n): `NOT_HOST`, `INVALID_TRANSITION`, `NOT_ALLOWED_IN_STRICT_FOCUS`, `STALE_PHASE`, `TIMER_MUST_BE_IDLE`, `GOALS_DISABLED`, `GOAL_WINDOW_CLOSED`, `GOAL_NOT_FOUND`, `CANNOT_KICK_SELF`, `PARTICIPANT_NOT_FOUND`, `INVALID_EXTERNAL_LINK`, `RATE_LIMITED`, `VALIDATION_FAILED`, `NICKNAME_TAKEN`, `ROOM_FULL`, `ROOM_LOCKED`, `ROOM_NOT_FOUND`, `ROOM_CLOSED`, `INVALID_TOKEN`, `KICKED`, `UNSUPPORTED_PROTOCOL_VERSION`, `FORBIDDEN_DESTINATION`, `BAD_REQUEST`, `INTERNAL_ERROR`.

### 4.7 Reglas de consistencia en el cliente

- El cliente guarda `knownVersion`.
- Evento con `version ≤ knownVersion` → se descarta (duplicado o anterior al snapshot).
- Evento con `version = knownVersion + 1` → se aplica.
- Evento con `version > knownVersion + 1` (hueco) → se envía `state.sync` y se ignoran los eventos hasta recibir el snapshot.
- El estado del cliente es `roomReducer(state, event)`: una función pura, idéntica para eventos en vivo y para fixtures de test.
- `PARTICIPANT_KICKED` con el propio `participantId`, o `KICKED` privado → se borra el token guardado, se corta la reconexión automática y se muestra la pantalla de expulsión.

---

## 5. Sincronización del reloj, desconexiones y reconexiones

### 5.1 Modelo: deadlines absolutos + offset estimado

El servidor **no envía ticks**. Envía, en cada cambio, el estado del reloj con instantes absolutos (`startedAtMs`, `endsAtMs`) en tiempo de servidor. Cada cliente calcula:

```
remaining = endsAtMs − estimatedServerNow()
estimatedServerNow() = performance.timeOrigin + performance.now() + offset
```

- Se usa `performance.now()` (monotónico) y no `Date.now()`, para que un cambio manual del reloj del sistema o un ajuste de NTP no altere la cuenta regresiva.
- **Estimación del offset** (algoritmo tipo NTP simplificado, sobre la misma conexión STOMP):
  1. El cliente registra `t0` (monotónico → epoch) y envía `time.ping {pingId}`.
  2. El servidor responde `TIME_PONG {pingId, serverTimeMs = ts}`.
  3. El cliente registra `t3`. `rtt = t3 − t0`; `offset = ts − (t0 + t3) / 2`.
  4. Se toman **5 muestras** al conectar (espaciadas 200 ms) y se usa la de **menor RTT**, porque es la de menor error (el error máximo es `rtt/2`). Se descartan muestras con `rtt > 1000 ms`.
  5. Se re-muestrea cada 5 min, al reconectar y al volver la pestaña a primer plano (`visibilitychange`).
- **Render**: un loop de `requestAnimationFrame` (o `setInterval` de 250 ms cuando la pestaña está oculta) recalcula desde el instante absoluto. No se acumula desvío aunque el navegador frene los timers de fondo.
- **Fin de fase**: el cliente **no avanza la fase por su cuenta**. Al llegar a `00:00` lo muestra y espera el `PHASE_CHANGED`, que en condiciones normales llega en menos de 100 ms porque el servidor transiciona exactamente en `endsAt`. Si no llega en 3 s, el cliente envía `state.sync`.
- Los sonidos y avisos de cambio de fase se disparan al recibir `PHASE_CHANGED`, no por la cuenta local.

### 5.2 Transiciones en el servidor

- Se inyecta `java.time.InstantSource` (en los tests, un reloj controlable).
- Después de cada mutación, todavía bajo el lock, `RoomService` programa **un único despertar por sala** en `room.nextDeadline()`, el plazo más próximo de cualquier tipo: el fin de la fase y, desde la fase 2, la gracia (60 s), la retención móvil (2 h), el traspaso de anfitrión, la sala vacía (15 min) y el TTL (12 h). Usa `DeadlineScheduler.schedule(roomId, at, task)`, implementado sobre `TaskScheduler.schedule(Runnable, Instant)`. Programar reemplaza el despertar anterior de la sala; si no queda ningún plazo, se cancela.
- Cuando el despertar llega: toma el lock de la sala → `room.advanceIfDue(now)`. Si ya no hay nada vencido (por una pausa, un skip o un stop, o porque el participante volvió, salió o fue expulsado), **no hace nada**: esa es la guarda, y no hace falta comparar `phaseSeq`. Cancelar el `ScheduledFuture` es una optimización, no la garantía.
- **Sin desvío acumulado**: la nueva fase empieza en `previous.endsAt`, no en `now`. Si el servidor estuvo frenado y `now` ya superó varios plazos, `advanceIfDue` hace **catch-up** en bucle (con un tope de iteraciones) y emite un único `PHASE_CHANGED` con el estado final.
- **Red de seguridad**: un barrido cada 5 s (`pomobros.timer.sweep-interval`; 200 ms en el perfil `test`) procesa cualquier plazo vencido cuyo despertar se haya perdido. Las salas sin nada vencido no se tocan.
- El scheduler (`taskScheduler`) usa hilos virtuales ([ADR 0009](docs/adr/0009-java-25-spring-boot-4.md)) y también lo usa el broker para los heart-beats.
- **Concurrencia**: cada sala tiene un `ReentrantLock`. Comandos, plazos y eventos de presencia de una sala se serializan. Los eventos se publican **dentro** del lock, en orden de `version`. Publicar en el broker en memoria solo encola, así que el lock se libera rápido; `preservePublishOrder` mantiene el orden por sesión.

### 5.3 Presencia, tipo de cliente y desconexiones

**Por qué distinguir móvil de escritorio.** Safari iOS y, en menor medida, Chrome Android suspenden o cierran los WebSockets de pestañas en segundo plano y con la pantalla bloqueada a los pocos segundos. Bloquear el teléfono para estudiar es justamente el uso deseado, así que en móvil la desconexión no puede tomarse como abandono. En escritorio, una desconexión que dura más de 60 s sí es una señal razonable de que la persona se fue.

**Detección del tipo de cliente** (`apps/web/src/realtime/clientKind.ts`, se calcula en cada `CONNECT`). Es `MOBILE` si se cumple **cualquiera** de estas condiciones; si no, es `DESKTOP`:

1. `navigator.userAgentData?.mobile === true` (User-Agent Client Hints; solo en navegadores Chromium).
2. `matchMedia('(pointer: coarse) and (hover: none)').matches`: el puntero principal es táctil y no hay hover (cubre teléfonos y tablets aunque el UA esté disfrazado de escritorio).
3. iPadOS, que se presenta como Mac: `navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1`.
4. Respaldo: el User-Agent coincide con `/Android|iPhone|iPad|iPod|Mobile/i`.

Las tablets se clasifican como `MOBILE`, porque sus sistemas también suspenden las pestañas en segundo plano.

**Sesgo deliberado hacia `MOBILE`.** Un falso `MOBILE` solo hace al sistema más indulgente (esa persona no rompe la racha por desconectarse). Un falso `DESKTOP` castiga injustamente a alguien cuyo sistema operativo le cortó la conexión. El error menos dañino es el primero.

**Limitaciones conocidas:**
- **Es declarativo y falsificable.** El servidor no puede verificar el tipo de dispositivo: el header lo envía el cliente, y cualquier señal del lado servidor (User-Agent, `Sec-CH-UA-Mobile`) también la controla el cliente. Alguien podría declararse `MOBILE` para no romper nunca la racha por desconexión. Se acepta: Pomobros es un juego social entre conocidos, sin premios, y el costo de un control robusto (atestación de dispositivo) es desproporcionado. Para dar transparencia, la UI muestra un ícono de móvil junto a cada participante así clasificado.
- **Laptops táctiles y convertibles** con teclado y trackpad se clasifican `DESKTOP` (puntero fino con hover). En modo tablet pueden pasar a `MOBILE` en la siguiente conexión.
- **"Ver versión de escritorio" en el teléfono** cambia el User-Agent, pero no las media queries de puntero (regla 2), que siguen detectándolo como `MOBILE`.
- **Escritorio con suspensión del equipo** (tapa cerrada): se trata como escritorio, así que cerrar la notebook durante un foco estricto rompe la racha después de la gracia. Es coherente con la regla.
- **Cerrar la app o la pestaña en el móvil** es una desconexión, no una salida explícita: en móvil, irse sin tocar "Salir" nunca rompe la racha. Es una consecuencia aceptada de la regla ([ADR 0019](docs/adr/0019-abandono-segun-tipo-de-cliente.md)).
- El tipo puede cambiar entre conexiones del mismo participante; manda el de la **conexión que se cortó**.

**Tabla de situaciones:**

| Situación | Detección | Tratamiento |
|---|---|---|
| Cierre de pestaña o navegación fuera | Frame de cierre WS → `SessionDisconnectEvent` | `Disconnected(since=now, clientKind)` y se programa la gracia (escritorio) o la retención (móvil). En `pagehide` el cliente intenta `sendBeacon` a `/api/rooms/{id}/leave` **solo si el usuario tocó "Salir"**; cerrar la pestaña cuenta como desconexión, no como salida |
| Corte de red, suspensión del equipo o pantalla bloqueada | Heartbeat STOMP (10 s/10 s; el servidor declara muerta la conexión tras unos 20–30 s sin tráfico) | Igual que arriba, con `since` = momento de detección. En escritorio, el abandono real se detecta entre ~80 y 90 s después del corte (heartbeat + 60 s de gracia) |
| Salida explícita ("Salir") | Comando `leave` (o beacon) | `Left(LEFT)` inmediato; si es comprometido del foco en curso en modo estricto → Dominó (escritorio y móvil) |
| Expulsión | Comando `participant.kick` | `Left(KICKED)`, token revocado, sesiones cerradas; Dominó solo por la excepción anti-trampa (§3.4) |
| Vence la gracia (escritorio) | Job de gracia | `Left(DISCONNECT_TIMEOUT)`; Dominó si correspondía; traspaso de anfitrión si era el anfitrión |
| Pasan 60 s con el anfitrión móvil desconectado | Job de traspaso | El rol pasa al conectado más antiguo; el ex anfitrión sigue en retención como miembro y, si vuelve, no recupera el rol |
| Vence la retención (móvil, 2 h) | Job de retención | `Left(INACTIVE_TIMEOUT)`; nunca Dominó |
| Se unió por `POST` y todavía no abrió el socket | Ninguna (el participante existe desde el `POST`) | `Disconnected(since=joinedAt)` con `clientKind` desconocido, que se toma como `DESKTOP`: si no conecta dentro de la gracia, `Left(DISCONNECT_TIMEOUT)`. Nunca hay Dominó, porque todavía no puede estar comprometido. Su primer `CONNECT` emite `PARTICIPANT_PRESENCE_CHANGED`. Regla de la fase 2: en la fase 1 no hay presencia |
| Reconexión antes del vencimiento | `CONNECT` con token válido | `Connected`, se cancelan los plazos, `PARTICIPANT_PRESENCE_CHANGED`. **Sin consecuencias** |
| Reconexión después del vencimiento | `CONNECT` con token válido (la sala sigue viva) | Vuelve como `MEMBER` con su apodo, si hay lugar (si no, `ROOM_FULL`), **aunque la sala esté cerrada a nuevas entradas**. El Dominó, si hubo, ya se aplicó |
| Quien salió con "Salir" vuelve con su token | `CONNECT` con token válido | Vuelve como `MEMBER` con su apodo, si hay lugar, **aunque la sala esté cerrada a nuevas entradas**; `PARTICIPANT_JOINED` |
| Persona nueva intenta unirse con la sala cerrada | `POST /api/rooms/{code}/participants` | `423 ROOM_LOCKED`; no se crea identidad ni token |
| Reconexión de un expulsado | `CONNECT` con token revocado | Se rechaza con `KICKED` |
| Segunda pestaña con el mismo token | `CONNECT` duplicado | La sesión nueva reemplaza a la vieja (`SESSION_REPLACED`) |
| La sala ya no existe (expiró o el servidor se reinició) | `CONNECT` rechazado con `ROOM_NOT_FOUND` | La UI muestra "La sala ya no existe" y ofrece crear una nueva; el token se borra |

### 5.4 Reconexión en el cliente

- **Identidad**: `reconnectToken` (256 bits aleatorios, prefijo `pbt_`) bajo la clave `pomobros:room:{roomId}`:
  - **Escritorio** → `sessionStorage`: sobrevive a recargas de la misma pestaña, y dos pestañas pueden ser dos participantes distintos (útil para probar y para compartir equipo).
  - **Móvil** → `localStorage` con vencimiento a las 12 h (el TTL de la sala): los sistemas móviles descartan pestañas en segundo plano y pueden perder el `sessionStorage`; sin el token, la persona volvería como un participante nuevo mientras el anterior sigue ocupando su apodo y su lugar durante la retención.
- **Estrategia**: `@stomp/stompjs` con backoff exponencial y jitter (1 s, 2 s, 4 s, 8 s, máximo 15 s). Reintenta de inmediato ante el evento `online` del navegador y al volver a primer plano.
- **Al reconectar**: re-suscribirse → recibir `ROOM_SNAPSHOT` → reemplazar el estado completo (no se intenta mergear) → re-muestrear el offset.
- **UI**: banner no intrusivo "Reconectando…". En escritorio, si hay un foco estricto en curso, muestra además la cuenta regresiva hasta `removalAtMs`, para que la persona sepa cuánto tiempo tiene antes de romper la racha. En móvil no hay cuenta de riesgo. El reloj sigue mostrándose con el último estado conocido, en gris.
- **Comandos durante la desconexión**: no se encolan; los controles se deshabilitan.
- **Salida explícita ("Salir")**: el token **no se borra**. Se corta la reconexión automática y se vuelve al lobby, que ofrece "Volver a la sala" mientras el token siga guardado (hasta que cierre la pestaña en escritorio, o 12 h en móvil) y la sala exista. Volver funciona aunque la sala esté cerrada a nuevas entradas.
- **Expulsión o token revocado**: no se reintenta; se borra el token y se muestra la pantalla correspondiente.
- **Fase 1**: el token siempre va en `sessionStorage` y se reintenta cada 2 s, sin backoff. Mientras tanto se muestra un aviso simple de "sin conexión" y los controles se deshabilitan. Un frame `ERROR` del servidor corta los reintentos. Si es `INVALID_TOKEN` o `ROOM_NOT_FOUND`, además se borra el token: la página vuelve a pedir el apodo o muestra que la sala no existe. El resto de esta sección llega con la fase 2 (§8).

### 5.5 Link externo en el cliente

- El link se muestra como un botón con el **dominio destacado** (`displayHost`), por ejemplo "Unirse a la llamada · discord.gg".
- Al activarlo se abre un diálogo de confirmación que muestra el dominio completo en ACE (Punycode) y la URL; solo al confirmar se abre con `target="_blank"` y `rel="noopener noreferrer"`.
- El cliente nunca interpreta la URL como HTML; se usa tal cual llegó normalizada desde el servidor.

---

## 6. Decisiones técnicas

Cada decisión tiene su ADR en [`docs/adr/`](docs/adr/README.md) con el contexto, las alternativas y las consecuencias. Las decisiones de producto están en §1.2.

| # | Decisión | Por qué | Alternativas descartadas | ADR |
|---|---|---|---|---|
| D1 | **Reloj autoritativo en el servidor con deadlines absolutos + offset estimado en el cliente** | Un solo árbitro; sin ticks; tolera que las pestañas en segundo plano frenen sus timers; un mensaje por transición | Ticks cada segundo; reloj en el cliente del anfitrión; ticks + deadlines | [0001](docs/adr/0001-reloj-autoritativo-con-deadlines-absolutos.md) |
| D2 | **STOMP sobre WebSocket nativo, sin SockJS** | Destinos, suscripciones, heartbeats y frames de error estándar; soporte de primera clase en Spring | SockJS; WS crudo con protocolo propio; SSE + REST; Socket.IO | [0002](docs/adr/0002-stomp-sobre-websocket-nativo.md) |
| D3 | **Simple broker en memoria, una sola instancia** | Coherente con salas en memoria; cero infraestructura extra; camino de escalado documentado | Broker relay desde el día uno; Redis pub/sub propio | [0003](docs/adr/0003-simple-broker-instancia-unica.md) |
| D4 | **HTTP para crear y unirse; STOMP para el tiempo real** | Errores HTTP claros y limitables; el token existe antes del socket | Todo por WS | [0004](docs/adr/0004-http-para-arranque-stomp-para-tiempo-real.md) |
| D5 | **Token opaco de reconexión, guardado hasheado; `sessionStorage` en escritorio, `localStorage` con vencimiento en móvil** | Sin claims necesarios; revocable (expulsión); robusto al descarte de pestañas en móvil | JWT; cookie; `localStorage` en todos los casos | [0005](docs/adr/0005-token-opaco-de-reconexion.md) |
| D6 | **`RoomMode` como interfaz sellada (Strategy) + `PhaseTimer` reutilizable** | El modo es el eje de variación; `switch` exhaustivos; timer testeable aislado | Herencia de `Room`; flags por modo; plugins dinámicos | [0006](docs/adr/0006-modo-de-sala-como-interfaz-sellada.md) |
| D7 | **Arquitectura hexagonal liviana, paquetes por feature, dominio sin Spring** | Dominio testeable en milisegundos; persistencia intercambiable | Capas clásicas con entidades JPA; módulos separados desde el inicio | [0007](docs/adr/0007-arquitectura-hexagonal-liviana.md) |
| D8 | **Un lock por sala + versión monotónica** | Serialización simple; detección de huecos en el cliente | Actor por sala; CAS optimista | [0008](docs/adr/0008-lock-por-sala-y-version-monotonica.md) |
| D9 | **Java 25 (LTS) + Spring Boot 4.x + hilos virtuales** | LTS vigente; records y tipos sellados encajan con el modelo | Java 21; Kotlin | [0009](docs/adr/0009-java-25-spring-boot-4.md) |
| D10 | **Maven (con Maven Wrapper)** | Convención estándar, muy difundida en el mercado Java; POM declarativo; integración directa con Spring Boot | Gradle (Kotlin DSL) | [0010](docs/adr/0010-maven-en-lugar-de-gradle.md) |
| D11 | **pnpm workspaces (solo JS) + Makefile en la raíz** | pnpm rápido y estricto; el Makefile une Maven y pnpm sin acoplarlos | Nx / Turborepo; npm workspaces | [0011](docs/adr/0011-pnpm-workspaces-y-makefile.md) |
| D12 | **Contrato en JSON Schema en `packages/protocol`; tipos TS generados; ejemplos como fixtures compartidos** | Una sola fuente de verdad; desalineaciones detectadas en el build | Tipos a mano; Java generado; AsyncAPI como fuente | [0012](docs/adr/0012-contrato-en-json-schema.md) |
| D13 | **Estado del frontend: reducer puro + Zustand** | Encaja con eventos push; testeable con fixtures | Redux Toolkit; TanStack Query; Context + useReducer | [0013](docs/adr/0013-estado-frontend-reducer-y-zustand.md) |
| D14 | **Epoch ms en el protocolo** | Aritmética directa del reloj sin parseo | ISO-8601 | [0014](docs/adr/0014-epoch-ms-en-el-protocolo.md) |
| D15 | **Una imagen Docker que sirve SPA y API desde el mismo origen; proveedor de hosting a decidir en la fase 3** | Sin CORS ni WS cross-origin; un solo servicio | SPA en CDN + API separada | [0015](docs/adr/0015-imagen-unica-mismo-origen.md) |
| D16 | **Código en inglés; UI y docs en español; i18n con `react-i18next`, catálogos JSON y lint contra textos sueltos en los componentes** | Convención profesional; i18n barata ahora y cara después | Textos en los componentes; FormatJS (react-intl) | [0016](docs/adr/0016-idiomas-e-i18n.md) |
| D17 | **Tipo de cliente declarado por el cliente con heurística sesgada a `MOBILE`** | Única señal disponible en el navegador; el error de clasificación menos dañino es el indulgente | Detección por User-Agent en el servidor; no distinguir | [0019](docs/adr/0019-abandono-segun-tipo-de-cliente.md) |
| D18 | **CSS Modules + variables CSS como tokens de diseño** | Sin runtime; scoping por componente; temas claro y oscuro simples | Tailwind; CSS-in-JS con runtime | [0023](docs/adr/0023-css-modules-y-tokens.md) |
| D19 | **Commits y PRs en inglés con Conventional Commits; squash merge; commitlint en CI** | Historial legible y uniforme; cambios incompatibles del contrato explícitos; habilita changelog automático | Mensajes libres; commits en español; gitmoji | [0025](docs/adr/0025-conventional-commits-en-ingles.md) |

---

## 7. Estrategia de testing

### 7.1 Pirámide y herramientas

| Nivel | Qué cubre | Herramientas | Cuándo corre |
|---|---|---|---|
| **Unit — dominio** | `PhaseTimer` (cada fila de §3.3, con y sin `PLANNING`), `SynchronousMode` (comprometidos, Dominó por causa y tipo de cliente, metas y `GOALS_DISABLED`), `Room` (anfitrión y traspaso a los 60 s en escritorio y móvil; el anfitrión original que vuelve queda como `MEMBER`; presencia con gracia y retención; expulsión con la excepción anti-trampa; cierre a nuevas entradas: permisos, idempotencia, rechazo de identidades nuevas, reingreso con token permitido para cada `LeaveReason` no expulsado (`LEFT`, `DISCONNECT_TIMEOUT`, `INACTIVE_TIMEOUT`) y rechazado para `KICKED`, el retirado que vuelve recupera su `participantId` y su apodo, no entra en los comprometidos del foco en curso, persistencia tras el traspaso; reserva de apodos (un apodo de un retirado o expulsado no se puede reutilizar); capacidad 16; ciclo de vida), value objects (`ExternalLink` con una tabla de URLs válidas e inválidas: `http:`, `javascript:`, userinfo, IDN, longitud) | JUnit 5, AssertJ, `InstantSource` falso | Cada commit (Surefire, `*Test`) |
| **Property-based — dominio** | Secuencias aleatorias de comandos, plazos, conexiones y desconexiones (con `ClientKind` aleatorio), expulsiones y cierres o aperturas de la sala que respetan las invariantes de §3.3 (incluida "con la sala cerrada, todo `PARTICIPANT_JOINED` corresponde a un `participantId` ya existente"); por ejemplo, "con solo clientes `MOBILE`, ninguna secuencia sin `leave`, sin `stop` en foco y sin expulsiones produce un Dominó" | jqwik | Cada commit |
| **Unit — aplicación** | `RoomService` con repositorio en memoria, `DeadlineScheduler` falso de avance manual y publisher que captura eventos; tiempo 100 % determinista | JUnit 5 | Cada commit |
| **Contrato** | Cada DTO serializado valida contra su JSON Schema (los tests de integración validan cada respuesta y cada mensaje reales); los `examples/` de lo que escribe el servidor (accesos, vista previa, mensajes) se leen en su DTO y se vuelven a escribir idénticos, y los de lo que lee (requests y comandos) se leen con las reglas estrictas de producción (golden); los tipos TS generados compilan y coinciden con el esquema; todo código de error del esquema tiene su clave `errors.<CODE>` en el catálogo `es` | networknt json-schema-validator (servidor), Ajv + Vitest (paquete `protocol`), `tsc`, json-schema-to-typescript | Cada commit |
| **Integración — servidor** | Spring Boot real con puerto aleatorio: REST (crear, unirse, `NICKNAME_TAKEN` con apodo bloqueado, `ROOM_FULL` en el 17.º, `423 ROOM_LOCKED` con la sala cerrada, `joinsLocked` en la vista previa, link inválido → Problem Details), STOMP extremo a extremo con `WebSocketStompClient` (varios clientes, autorización por destino, snapshot al suscribirse, orden de eventos, reemplazo de sesión, `clientKind` por header, gracia y retención con valores cortos, expulsión → `KICKED` privado + sesión cerrada + `CONNECT` rechazado; `room.lock` → `ROOM_LOCK_CHANGED` a todos; con la sala cerrada se acepta el `CONNECT` de un participante que se reconecta y el de un retirado por `leave` que vuelve con su token, y se rechaza con `KICKED` el de un expulsado) | `@SpringBootTest`, `WebSocketStompClient`, Awaitility | Cada commit (Failsafe, `*IT`, fase `verify`) |
| **Arquitectura** | El paquete `domain` no importa Spring ni Jackson; nadie fuera de la infraestructura llama a `Instant.now()` | ArchUnit | Cada commit |
| **Unit — frontend** | `roomReducer` con los fixtures de `packages/protocol/examples`; `clockSync` (offset, selección por RTT mínimo, monotonía); `clientKind` (matriz de UA, `userAgentData`, media queries y `maxTouchPoints` simulados); `useCountdown` con timers falsos; huecos de versión; manejo de `KICKED` | Vitest | Cada commit |
| **Componentes — frontend** | Reloj (con y sin fase de planificación), participantes (íconos de móvil, menú de expulsión solo para el anfitrión), interruptor de cierre de la sala (solo para el anfitrión) e insignia "Sala cerrada" para todos, pantalla del lobby para una sala cerrada, metas, diálogo del link externo (muestra el dominio antes de abrir), banner de reconexión (cuenta de riesgo solo en escritorio), pantalla de expulsión; accesibilidad básica | Vitest + React Testing Library + jest-axe | Cada commit |
| **i18n** | Lint `i18next/no-literal-string` en JSX; extracción de claves (`i18next-cli extract --ci`) que falla si una clave usada no existe en `es` o si hay claves huérfanas; claves tipadas; test que renderiza las pantallas con un idioma pseudo-localizado para detectar textos sin traducir | ESLint, i18next-cli, `tsc`, Vitest | Cada commit (la pseudo-localización, en la fase 3) |
| **E2E** | Contextos de navegador contra el backend real con duraciones cortas: crear y unirse por link; reloj sincronizado (dos contextos muestran el mismo segundo); sala sin micro-meta (sin fase de planificación); metas y resultados; Dominó al cerrar un contexto **de escritorio** en modo estricto; **no** hay Dominó al cortar un contexto **emulado como móvil** (`devices['iPhone 15']`); Dominó por "Salir" en móvil; reconexión con `context.setOffline()` dentro y fuera de la gracia; traspaso de anfitrión (y el anfitrión original vuelve como miembro); expulsión (el expulsado ve la pantalla, no puede reconectar ni reingresar con el mismo apodo); cierre a nuevas entradas (un tercer navegador ve "Sala cerrada"; un participante existente recarga y sigue en la sala; otro toca "Salir" y vuelve con "Volver a la sala" con su mismo apodo; al reabrirla, el tercero puede entrar); link externo con confirmación | Playwright | Cada PR |
| **Carga** | 200 salas × 8 clientes STOMP; latencia de difusión p95 y memoria por sala | Gatling (Java DSL, `gatling-maven-plugin`) | Fase 3, manual o nocturno |
| **Mutación** | Calidad de los tests del dominio | PIT (`pitest-maven`) | Fase 3, nocturno |

### 7.2 Principios

- **El tiempo es una dependencia.** Nada en dominio ni en aplicación llama a `Instant.now()` o `System.currentTimeMillis()`; se inyecta `InstantSource` (lo hace cumplir ArchUnit).
- **Fixtures compartidos.** Los mismos JSON de `packages/protocol/examples/` son golden files del backend (vía `testResources` de Maven) y entrada del reducer del frontend: si el contrato cambia, fallan ambos lados.
- **Escenarios de negocio con nombre.** Los tests se nombran como reglas (`desktopDisconnectDuringStrictFocus_triggersDominoAfterGrace_evenIfFocusAlreadyEnded`, `mobileDisconnect_neverTriggersDomino`, `kickingPendingAbandoner_resolvesAsDomino`).
- **Sin caracteres invisibles en el código.** `SourceHygieneTest` falla si un archivo de `src/` contiene controles bidireccionales, caracteres de ancho cero, separadores de línea u otros controles ("Trojan Source").
- **Sin `sleep` en los tests.** Integración y E2E usan Awaitility o las esperas de Playwright con duraciones cortas configuradas por perfil (gracia y retención también se acortan en `test` y `e2e`).
- **Objetivos de cobertura** (guía, no meta): dominio ≥ 90 % de líneas y ≥ 75 % de mutantes muertos; aplicación ≥ 80 %. JaCoCo genera el informe en `verify`; la cobertura de infraestructura se garantiza con los tests de integración, no con un porcentaje.

### 7.3 CI (GitHub Actions)

- `server.yml`: `actions/setup-java` (Temurin 25, `cache: maven`) → `./mvnw -B -ntp verify` en `apps/server` (Surefire, Failsafe, ArchUnit, Spotless check, JaCoCo). Corre en todos los PRs, sin filtro de rutas: un check obligatorio filtrado dejaría esperando a los PRs que no tocan el servidor. Publica los informes de tests y cobertura como artifacts.
- `web.yml`: `pnpm install --frozen-lockfile` → `pnpm -r check:generated lint typecheck test build` (`check:generated` regenera los tipos de `protocol` en memoria y falla si difieren de los commiteados; el `lint` de la web incluye ESLint, Prettier y el chequeo de claves de i18n). Existe desde el protocolo v1; `lint`, `build` y la web se sumaron con el scaffold de la web. Sin filtro de rutas, como `server.yml`.
- `e2e.yml`: instala Chromium y WebKit con sus librerías (`playwright install --with-deps`) y corre `make e2e`: construye el jar único con la SPA en modo `e2e`, lo levanta con el perfil `e2e` y corre Playwright (Chromium, WebKit y emulación de móvil). Ante un fallo guarda el informe, con traces y videos. Existe desde el inicio de la fase 2, sin filtro de rutas, como los demás.
- `pr-title.yml`: valida con commitlint el título del PR y los mensajes de sus commits (Conventional Commits, scopes del repo; ver §2, *Convenciones del repositorio*).
- Protección de `main`: PR obligatorio con los cuatro workflows en verde; merge solo por squash.

---

## 8. Plan en 3 fases

### Fase 1 — Fundaciones y reloj sincrónico de punta a punta ("walking skeleton")

**Objetivo:** dos navegadores ven el mismo reloj, controlado por el anfitrión, con la arquitectura definitiva en su lugar.

| Entregable | Detalle |
|---|---|
| Monorepo operativo | Estructura de §2, Maven Wrapper y `pom.xml` (Spring Boot parent, Surefire, Failsafe, Spotless, JaCoCo), pnpm workspace, Makefile, EditorConfig, ESLint + Prettier, `.gitignore` |
| Convenciones del repo | `commitlint.config.js` con los scopes, hook opcional `lefthook.yml`, plantilla de PR en inglés, sección de convenciones en el README, comandos del Makefile en `CLAUDE.md` |
| CI | Workflows `server`, `web` y `pr-title` en verde; protección de `main` con squash merge |
| ADRs | Los ADRs de `docs/adr/` se mantienen al día: toda decisión nueva o revertida suma un ADR (y actualiza `CLAUDE.md` si cambia una de sus reglas) |
| i18n base | `react-i18next` configurado, catálogo `es` con namespaces, lint de textos sueltos activo desde el primer componente |
| `packages/protocol` v1 | Esquemas de envelope, REST, comandos y eventos del reloj, participantes y snapshot; generación de tipos TS; ejemplos |
| Dominio | Value objects (incluido `ExternalLink`), `PhaseTimer` completo (tabla §3.3, con y sin `PLANNING`), `RoomMode` sellado con `SynchronousMode` (solo el reloj), `Room` con participantes, capacidad y anfitrión (sin presencia avanzada) |
| Aplicación e infraestructura | `RoomService`, `InMemoryRoomRepository`, `DeadlineScheduler` sobre `TaskScheduler`, REST (crear, vista previa, unirse) con Problem Details, STOMP (auth en el `CONNECT`, autorización por destino, snapshot al suscribirse, comandos `timer.*`, `time.ping`, `state.sync`) |
| Frontend | Lobby (crear y unirse por código o link, formulario de configuración con tiempo de micro-meta y link), vista de sala con reloj, fase, ciclo, lista de participantes, controles de anfitrión y botón del link externo con confirmación; `clockSync`; `roomReducer` + store; manejo de huecos de versión |
| Tests | Unit y property del dominio, aplicación, contrato, integración STOMP con dos clientes, reducer y clockSync |

**Criterio de terminado:** con `make dev`, dos navegadores en la misma sala muestran el mismo segundo; pausar, reanudar y saltar desde el anfitrión se refleja en ambos en menos de 200 ms en local; las transiciones automáticas ocurren sin intervención, con y sin fase de planificación; CI en verde.

### Fase 2 — Funcionalidades sociales, moderación y resiliencia

**Objetivo:** el MVP funcionalmente completo.

| Entregable | Detalle |
|---|---|
| Micro-metas | Fase de planificación con UI de meta (si la sala la tiene); `goal.set` y `goal.result`; metas visibles por participante; resultado en el recreo; `GOALS_DISABLED` |
| Presencia y reconexión | Detección por cierre y heartbeat; `clientKind` (detección en el cliente, header, ícono en la UI); gracia de 60 s en escritorio y retención de 2 h en móvil; reconexión con backoff y snapshot; almacenamiento del token según el tipo de cliente; banner de reconexión; reemplazo de sesión entre pestañas; traspaso de anfitrión |
| Modo estricto y racha | Comprometidos, Dominó (todas las causas de §3.4 según el tipo de cliente), `streak` current y best, restricciones de pausa, skip y stop en foco, aviso del Dominó con apodo |
| Moderación | `participant.kick`, `PARTICIPANT_KICKED`, `KICKED` privado, revocación del token, bloqueo del apodo, excepción anti-trampa del Dominó, UI de expulsión (menú del anfitrión con confirmación + pantalla del expulsado); `room.lock` / `room.unlock`, `ROOM_LOCK_CHANGED`, `423 ROOM_LOCKED`, `joinsLocked` en la vista previa y el snapshot, interruptor del anfitrión, insignia y pantalla del lobby |
| Configuración | `settings.update` con sus reglas (link en cualquier momento, el resto solo con el reloj detenido) |
| Ciclo de vida | Expiración de salas sin participantes no retirados (15 min) y TTL (12 h); `room.close`; `ROOM_CLOSED` en la UI |
| Protección básica | Rate limiting de creación, unión y consulta por IP; rate limit de comandos por sesión; validación exhaustiva; límites de tamaño STOMP |
| Tests | E2E con Playwright para todos los flujos de §7.1 (incluida la emulación de móvil); integración de gracia, retención, Dominó y expulsión; workflow `e2e` en CI |

**Criterio de terminado:** todos los escenarios E2E en verde en CI; una sesión real de 3 personas (al menos una desde un teléfono que bloquea la pantalla durante el foco) durante 2 ciclos completos en modo estricto, sin Dominós espurios (prueba manual documentada).

### Fase 3 — Calidad de producción, despliegue y preparación para lo que sigue

**Objetivo:** que sea publicable, mostrable en un portfolio y que demuestre la extensibilidad.

| Entregable | Detalle |
|---|---|
| Decisión de hosting | Comparativa de proveedores (soporte de WebSockets de larga duración, límites del plan gratuito, región, costos) → ADR nuevo |
| Observabilidad | Actuator (salud, info), métricas Micrometer (salas activas, sesiones conectadas por `clientKind`, latencia de difusión, comandos rechazados por código, Dominós por motivo, expulsiones, salas cerradas a nuevas entradas e intentos rechazados por `ROOM_LOCKED`), logs estructurados JSON con `roomId` y `participantId` en el MDC |
| Rendimiento | Prueba de carga con Gatling contra los objetivos de §1.5; informe en `docs/performance.md`; ajustes de los límites |
| Seguridad | Headers (CSP, HSTS, Referrer-Policy), orígenes permitidos en el endpoint WS, revisión de dependencias (Dependabot para Maven y pnpm), revisión de los vectores de §5 (token, expulsión, `clientKind`) y del link externo (validación, homógrafos, `noopener`) |
| UX y accesibilidad | Sonido y Notification API opcionales al cambiar de fase, título de pestaña con la cuenta regresiva, `aria-live`, auditoría axe/Lighthouse ≥ 95 en accesibilidad, diseño responsive, tema claro y oscuro |
| i18n | Verificación con pseudo-localización; documentación de cómo agregar un idioma (sin entregar otro catálogo) |
| Despliegue | Dockerfile multi-stage (build de la SPA → recursos estáticos de Spring → `mvnw package` → imagen JRE mínima), despliegue en el hosting elegido, dominio y TLS, workflow de deploy al hacer merge en `main` |
| Documentación | README de portfolio (demo GIF, arquitectura, decisiones), AsyncAPI 3 generado sobre los esquemas, diagramas actualizados |
| Base para PWA | Manifest e íconos (sin service worker todavía), verificación de instalabilidad |
| Prueba de extensibilidad | Spike de un `CooperativeMode` mínimo **solo en dominio y tests** (relojes por participante con `scope: PARTICIPANT`), que demuestre que sumar un modo no toca `Room` ni la infraestructura. No se expone en la UI |
| Calidad de tests | PIT sobre el dominio con el umbral de §7.2 |

**Criterio de terminado:** URL pública estable; prueba de carga dentro de los objetivos; el spike del modo cooperativo compila y pasa sus tests sin modificar código existente fuera de las extensiones previstas.

---

## 9. Preguntas abiertas

No quedan preguntas que afecten al modelo o al contrato.

1. **Hosting** (Fly.io, Render, Railway, un VPS propio…): se decide en la fase 3, con un ADR propio.
