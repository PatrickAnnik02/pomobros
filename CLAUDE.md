# CLAUDE.md

Guía para trabajar con Claude Code en Pomobros. Es un índice: las reglas completas están en [`SPEC.md`](SPEC.md) y en los ADRs de [`docs/adr/`](docs/adr/README.md). Si este archivo y el SPEC se contradicen, manda el SPEC; corregí este archivo.

## Qué es

Pomobros es un Pomodoro social para estudiar en grupo. Se entra a una sala sin cuenta, con un link o un código y un apodo. El reloj es compartido y lo controla el servidor; hay micro-metas, una racha de sala y un modo estricto llamado "Efecto Dominó". Es un proyecto de aprendizaje y de portfolio, pero se trabaja con calidad profesional: no se simplifica por ser un proyecto de aprendizaje.

Stack: Java 25 + Spring Boot 4 (Maven) · STOMP sobre WebSocket nativo · React + Vite + TypeScript · monorepo con pnpm workspaces y un Makefile en la raíz.

## Estado actual

Fase 1 terminada y fase 2 en curso (SPEC v0.3, ADRs 0001–0025). Ya están las herramientas del repo (pnpm workspace, Makefile, commitlint, lefthook, workflow `pr-title`) el scaffold del servidor (`apps/server`: Spring Boot 4.2, reglas de ArchUnit, Spotless, JaCoCo, workflow `server`) el reloj de fases (`room/domain/timer`: `PhaseTimer`, `PhasePlan`, `TimerState`) los value objects de la sala (`RoomCode`, `Nickname`, `RoomSettings`, `ExternalLink`, `TokenHash`; ids en `shared/id`) y el agregado `Room` con el modo sincrónico (`room/domain/mode`: `RoomMode`, `SynchronousMode`; eventos en `room/domain/event`), sin presencia avanzada, comprometidos, racha ni Dominó (fase 2). Está el protocolo v1 de la fase 1 (`packages/protocol`: esquemas, ejemplos, tipos TS generados y tests de contrato en TS y Java; workflow `web`). Está la capa de aplicación (`RoomService`, con el lock por sala y un despertar por sala en el próximo plazo) y su infraestructura: REST (crear, vista previa, unirse) con Problem Details y STOMP (auth en el `CONNECT`, autorización por destino, snapshot al suscribirse, comandos `timer.*`, `time.ping` y `state.sync`), con tests de integración que validan cada respuesta y mensaje contra el esquema. Está el scaffold de la web (`apps/web`: Vite, React, TypeScript 6.0.3, ESLint + Prettier, react-i18next con claves tipadas y chequeo con i18next-cli, Vitest con React Testing Library y jest-axe, CSS Modules con tokens; `make dev` y `make build`). Están el lobby y la sala (`features/lobby`, `features/room`): crear y unirse por código o link, reloj compartido con `clockSync` y `useCountdown`, controles del anfitrión, participantes y link externo con confirmación. Por debajo están `RoomConnection` sobre @stomp/stompjs, `roomReducer` con un store de Zustand y el manejo de huecos de versión. El servidor sirve la SPA en `/r/{code}`. Con esto se cerró el criterio de terminado de la fase 1. La fase 2 empezó con los E2E de Playwright de esos flujos (`apps/web/e2e`, `make e2e`, workflow `e2e`): corren sobre el jar único con la SPA en modo `e2e` y el perfil `e2e` del servidor en `:8090`. Quedan para la fase 2 la presencia, la reconexión con backoff y el banner, y el modo estricto completo. El plan de trabajo está en §8 del SPEC.

## Qué leer según la tarea

Leé solo la sección que necesites; el SPEC es largo.

| Tarea | Dónde |
|---|---|
| Alcance, qué entra y qué no | SPEC §1 |
| Estructura de carpetas, convenciones del repo | SPEC §2 |
| Dominio, `PhaseTimer`, reglas del modo sincrónico | SPEC §3 (la tabla de transiciones e invariantes está en §3.3) |
| REST, STOMP, comandos, eventos, errores | SPEC §4 y `packages/protocol` |
| Reloj, presencia, tipo de cliente, reconexión | SPEC §5 |
| Por qué se eligió cada tecnología | SPEC §6 y el ADR enlazado |
| Tests y CI | SPEC §7 |
| Qué hacer y en qué orden | SPEC §8 |

## Reglas que valen siempre

**Idiomas** ([ADR 0016](docs/adr/0016-idiomas-e-i18n.md))
- En inglés: código, identificadores, comentarios, nombres de eventos y comandos, campos, enums, códigos de error y payloads. También los textos del servidor (`title`, `detail`, `message`), que son para desarrolladores.
- En inglés también: commits, PRs y ramas (ver *Git*).
- En español: la UI y la documentación (`SPEC.md`, ADRs, README, este archivo).
- La UI no tiene textos literales: todo pasa por `react-i18next`, y el lint `i18next/no-literal-string` lo verifica. Los errores del servidor se muestran traduciendo su `code` estable (`errors.<CODE>`).
- Las claves de traducción se escriben literales, para que i18next-cli las vea: nada de `` t(`phase.${phase}`) ``. Usá un `switch`. La única excepción es `errors:<CODE>`. En español, cada clave con `count` lleva `_one`, `_many` y `_other` (SPEC §2).

**Git** ([ADR 0025](docs/adr/0025-conventional-commits-en-ingles.md), SPEC §2, *Convenciones del repositorio*)
- Conventional Commits 1.0.0: `<type>(<scope>)!: <subject>`.
- Scopes cerrados: `server`, `web`, `protocol`, `infra`, `docs`, `adr`, `deps`, `repo`.
- Subject en imperativo, en minúscula, sin punto final y con un máximo de 72 caracteres.
- Ramas `<type>/<short-description>` en kebab-case.
- El título del PR sigue el mismo formato que un commit. La descripción usa la plantilla `.github/pull_request_template.md`. El merge a `main` es por squash.
- No agregues líneas de atribución a commits ni a PRs (ya están desactivadas en `.claude/settings.json`).
- No hagas commit ni push sin que te lo pidan.

**Arquitectura** ([ADR 0007](docs/adr/0007-arquitectura-hexagonal-liviana.md))
- `domain` es Java puro: sin Spring, sin Jackson, sin I/O.
- Los puertos están en `application`: `RoomRepository`, `DeadlineScheduler`, `RoomEventPublisher`, `TokenIssuer`. Los adaptadores están en `infrastructure`.
- ArchUnit hace cumplir las dependencias permitidas, en `apps/server/src/test/java/dev/pomobros/ArchitectureTest.java`. Si falla, se corrige el diseño, no el test.
- Los modos de sala implementan la interfaz sellada `RoomMode` ([ADR 0006](docs/adr/0006-modo-de-sala-como-interfaz-sellada.md)) y viven en su mismo paquete, `room/domain/mode`: sin módulos JPMS, una interfaz sellada no admite clases de otro paquete. Sumar un modo no toca `Room`, ni la infraestructura WS, ni el repositorio (SPEC §2 y §3.6).

**Reloj y concurrencia** ([ADR 0001](docs/adr/0001-reloj-autoritativo-con-deadlines-absolutos.md), [0008](docs/adr/0008-lock-por-sala-y-version-monotonica.md), [0014](docs/adr/0014-epoch-ms-en-el-protocolo.md))
- El servidor es la fuente de verdad. Los tiempos viajan como deadlines absolutos en epoch ms (`startedAtMs`, `endsAtMs`); no hay ticks.
- Toda mutación de una sala (comando, plazo o presencia) ocurre bajo su lock. Cada cambio observable incrementa `version` en 1, y los eventos se publican dentro del lock, en orden de versión.
- `PhaseTimer` no conoce el modo estricto. Antes de cada mutación de una sala se aplica `room.advanceIfDue(now)`, y sus eventos se publican aunque el comando que sigue se rechace (SPEC §3.3, *Contrato de `PhaseTimer`* y *Contrato de `Room`*).
- El tiempo es una dependencia. Nada en `domain` ni en `application` llama a `Instant.now()` ni a `System.currentTimeMillis()`. Se inyecta `java.time.InstantSource`, que en los tests es uno falso (SPEC §5.2 y §7.2), y ArchUnit lo hace cumplir.

**Contrato** ([ADR 0012](docs/adr/0012-contrato-en-json-schema.md))
- `packages/protocol` es la fuente de verdad. Para cambiar el protocolo, primero se modifican el JSON Schema y los ejemplos, y después el código del servidor y del cliente.
- Los tipos TS se generan desde los esquemas (`make protocol`) y no se editan a mano. La CI falla si el código generado tiene diferencias.
- Los ejemplos son fixtures *golden* de ambos lados: `examples/<esquema>/<caso>.json` (SPEC §2, *Convención de los ejemplos*). Cada mensaje, comando y request o respuesta tiene al menos uno.
- El esquema v1 crece por fases sin romper: describe lo que el servidor implementa, y la fase 2 suma campos y mensajes (SPEC §4.1).
- Un `$ref` no lleva `description` ni otras palabras clave al lado: el generador duplicaría el tipo (`EpochMs1`).
- Los errores siguen RFC 9457 (Problem Details), con un `code` estable del catálogo de §4. Todos lo llevan: los que responde Spring MVC por su cuenta salen con `BAD_REQUEST` y las fallas inesperadas con `INTERNAL_ERROR`, sin detalles (SPEC §4.2).
- Los rechazos de STOMP son un frame `ERROR` con el código en el header `message`. El interceptor lo manda por `clientOutboundChannel` y descarta el frame: con `preserveReceiveOrder`, una excepción lanzada en un interceptor solo se registra en el log (SPEC §4.3).
- Los errores de validación del dominio llevan el campo con el nombre de SPEC §3.2 (`DomainException.field()`); el adaptador lo traduce a la ruta del request.
- Todo cambio incompatible lleva `!` y un footer `BREAKING CHANGE:`.

**Testing** (SPEC §7)
- Backend: unitarios con sufijo `*Test` (Surefire), integración con sufijo `*IT` (Failsafe).
- Los tests de dominio cubren cada fila de la tabla de §3.3 y las reglas de §3.4, más propiedades con jqwik sobre las invariantes.
- Los tests se nombran como reglas de negocio (por ejemplo, `mobileDisconnect_neverTriggersDomino`).
- Sin caracteres invisibles en el código (lo verifica `SourceHygieneTest`). El formateador convierte los escapes `\uXXXX` en caracteres literales: escribilos con `Character.toString(codePoint)`.
- No se usa `sleep`: los tests esperan con Awaitility o con las esperas de Playwright, y usan duraciones cortas configuradas por perfil.
- Los E2E buscan la UI por rol y por los textos del catálogo `es` con claves tipadas (`e2e/support/i18n.ts`), nunca con textos literales. Cada persona es un contexto nuevo (`newPerson()`). Sin reintentos (SPEC §2, *Herramientas JS*).
- Los mismos ejemplos de `packages/protocol/examples/` alimentan los tests del backend y del frontend.

**Java y Maven** (SPEC §2, *Herramientas Java*)
- Usá siempre `./mvnw` (o `make`), nunca un `mvn` del sistema.
- Las versiones que Spring Boot no gestiona van fijadas en las `properties` del `pom.xml`.
- El código Java se formatea con `make format` (palantir-java-format); `verify` falla si no está formateado.

**Dependencias JS** (SPEC §2, *Herramientas JS*)
- Node.js 26 y pnpm 12. Las versiones se fijan exactas y el lockfile se commitea.
- La web usa TypeScript 6.0.3 y el protocolo 7.0.2: typescript-eslint todavía no soporta TypeScript 7 (SPEC §2). No subas la web a 7 hasta que lo soporte.
- No agregues excepciones a la antigüedad mínima de pnpm (`minimumReleaseAgeExclude`). Si una versión es demasiado nueva, usá la anterior.
- Todo script de instalación de una dependencia se aprueba o rechaza explícitamente en `allowBuilds` de `pnpm-workspace.yaml`, con un comentario que explique por qué.

## Decisiones y documentación

- Si una tarea exige una decisión de producto o de arquitectura que el SPEC no cubre, o si algo es ambiguo, preguntá antes de decidir.
- Si una decisión cambia, actualizá todas las secciones afectadas del SPEC y registrala en un ADR. Si afecta a una regla de este archivo, actualizalo también.
- Un ADR aceptado no se edita para cambiar la decisión: se crea uno nuevo que lo reemplaza, el viejo pasa a `Reemplazada por NNNN` y se actualiza el índice en `docs/adr/README.md`.
- Sí se permiten las correcciones menores y las aclaraciones que confirman algo ya decidido, indicando la versión del SPEC.

## Comandos

| Comando | Qué hace |
|---|---|
| `make` | Lista los comandos disponibles |
| `make install` | Instala las herramientas JS desde el lockfile |
| `make hooks` | Instala el hook opcional `commit-msg` (commitlint) |
| `make test` | Todas las verificaciones: `mvnw verify` del servidor (tests, ArchUnit, Spotless, JaCoCo) y, en los paquetes JS, tipos generados al día, `lint`, `typecheck` y `test` (requiere `make install`) |
| `make dev` | Levanta el servidor (perfil `dev`, `:8080`) y la web (`:5173`) juntos |
| `make format` | Formatea el servidor (Spotless) y la web (Prettier) |
| `make e2e` | Construye el jar con la SPA en modo `e2e` y corre Playwright sobre él (perfil `e2e`, `:8090`); `ARGS='--project=chromium'` pasa opciones |
| `make build` | Construye la SPA y la empaqueta con el servidor en un único jar |
| `make protocol` | Regenera los tipos TS de `packages/protocol` desde los esquemas |
| `pnpm --filter @pomobros/protocol test` | Corre solo los tests de contrato del protocolo |
| `pnpm --filter web <script>` | Un script de la web: `dev`, `build`, `build:e2e`, `lint`, `format`, `typecheck`, `test`, `e2e` |
| `cd apps/server && ./mvnw test -Dtest=NombreTest` | Corre una sola clase de tests unitarios |
| `printf '%s' "<mensaje>" \| pnpm exec commitlint` | Valida un mensaje de commit o un título de PR |

