# 0010. Maven en lugar de Gradle

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El borrador v0.1 del SPEC proponía Gradle con Kotlin DSL. Pomobros es un proyecto de aprendizaje y portfolio orientado al mercado Java, donde Maven sigue siendo la herramienta de build más extendida en proyectos empresariales y en la documentación de Spring. El backend es, por ahora, un único módulo. La generación de tipos TypeScript del contrato vive en el lado de pnpm, así que el build Java no necesita tareas personalizadas complejas.

## Decisión
Usar **Maven** con **Maven Wrapper** (`mvnw`, versión fijada) en `apps/server`, con `spring-boot-starter-parent` como POM padre.
- Tests unitarios con Surefire (`*Test`) y de integración con Failsafe (`*IT`, fase `verify`).
- Formato con el plugin de Spotless para Maven; cobertura con JaCoCo; mutación con `pitest-maven`; carga con `gatling-maven-plugin`.
- `../../packages/protocol` se declara como `testResource`, para que los tests lean los esquemas y los ejemplos del contrato desde el classpath.
- Comandos de entrada: `./mvnw verify` (CI y `make test`) y `./mvnw spring-boot:run` (`make dev`).

## Alternativas consideradas
- **Gradle (Kotlin DSL)**: builds incrementales y caché más potentes, configuración programable y tipada. Se descarta porque el beneficio de rendimiento no es relevante en un único módulo, la flexibilidad no se necesita, y Maven tiene más valor de aprendizaje y empleabilidad para este proyecto.

## Consecuencias
- Convención sobre configuración: estructura y ciclo de vida estándar que cualquier desarrollador Java reconoce.
- El POM es más verboso y la lógica de build a medida es más incómoda (se evita: la generación de código va del lado JS).
- Sin caché de build entre ejecuciones locales al nivel de Gradle; en CI se cachea `~/.m2` (`actions/setup-java` con `cache: maven`).
- Si el backend crece, se convierte en un multi-módulo Maven con un POM agregador (`pomobros-domain`, `pomobros-app`).
