# 0018. Racha de sala y Efecto Dominó

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
La mecánica social central es el compromiso grupal: si alguien abandona un bloque de foco en modo estricto, el grupo entero pierde la racha. Sin persistencia, la racha no puede durar más que la sala. Hay que definir con precisión qué cuenta, qué la corta y qué hace el anfitrión durante un foco estricto.

## Decisión
- **Racha de sala**: `current` (bloques de foco completados seguidos) y `best`, que viven y mueren con la sala.
- Un foco que termina sin romperse suma 1. Un `skip` del foco (solo fuera del modo estricto) no suma ni corta. `stop` fuera del modo estricto **conserva** la racha.
- **Comprometidos** del bloque N: los conectados al empezar el foco N. Quien entra durante el foco **no queda comprometido** con ese bloque.
- **Efecto Dominó** (solo en modo estricto): el abandono de un comprometido rompe el bloque y pone `current = 0`. Las causas y su tratamiento según el tipo de cliente están en el ADR 0019; la expulsión, en el ADR 0022.
- En foco estricto, el anfitrión **no puede pausar ni saltar**, y `stop` cuenta como **abandono del anfitrión**.
- `DOMINO_TRIGGERED` **muestra el apodo** de quien abandonó.

## Alternativas consideradas
- **Racha por persona además de la grupal**: más complejidad sin aportar a la mecánica social.
- **Anonimizar el Dominó**: menos presión social; se descarta porque la presión es parte de la mecánica.
- **Permitir pausa en foco estricto**: vaciaría de sentido el modo estricto.
- **Bloquear la entrada durante el foco**: más fricción; se prefiere dejar entrar sin comprometer.

## Consecuencias
- Reglas evaluables de forma determinista y testeables con propiedades (por ejemplo, la racha nunca es negativa).
- Mostrar el apodo puede generar incomodidad; es una decisión de producto consciente.
- Al evaluarse al vencer la gracia, el Dominó puede ocurrir después de terminado el foco; como el efecto es poner la racha en 0, el orden no altera el resultado.
