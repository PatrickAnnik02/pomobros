# 0019. Abandono por desconexión según el tipo de cliente

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
El borrador v0.1 consideraba abandono cualquier desconexión que no se recuperara en 30 s. Pero Safari iOS y, en menor medida, Chrome Android suspenden o cierran los WebSockets de las pestañas en segundo plano o con la pantalla bloqueada a los pocos segundos. Bloquear el teléfono para estudiar es justamente el uso deseado, así que esa regla rompería la racha de forma injusta. En escritorio, en cambio, una desconexión prolongada sí indica razonablemente que la persona se fue.

## Decisión
- **Escritorio** (`DESKTOP`): abandona quien se desconecta durante un foco al que está comprometido y no vuelve en un **período de gracia de 60 s**. Se evalúa al vencer la gracia, aunque el foco ya haya terminado.
- **Móvil** (`MOBILE`): la desconexión **nunca** cuenta como abandono; solo la salida explícita (botón "Salir" o beacon). El desconectado se conserva **2 h** (retención) y luego se retira por inactividad, sin Dominó.
- La salida explícita y el `stop` del anfitrión en foco estricto cuentan como abandono en ambos tipos.
- **Detección del tipo de cliente**, en el navegador y en cada `CONNECT` (header `x-pomobros-client-kind`). Es `MOBILE` si se cumple cualquiera de: `navigator.userAgentData.mobile`; `(pointer: coarse) and (hover: none)`; iPadOS (`MacIntel` con `maxTouchPoints > 1`); User-Agent móvil como respaldo. Las tablets cuentan como `MOBILE`.
- **Sesgo deliberado hacia `MOBILE`**: un falso móvil solo hace al sistema más indulgente; un falso escritorio castiga injustamente.
- Se aplica el tipo de la **conexión que se cortó**. Un valor ausente o inválido se toma como `DESKTOP`.
- La UI muestra un ícono de móvil junto a cada participante así clasificado.

## Alternativas consideradas
- **(a) Gracia más larga para todos (2–3 min)**: detecta tarde el abandono real en escritorio y aun así no cubre un teléfono bloqueado durante 25 min.
- **(c) Aceptar el corte en móvil como parte del modo estricto**: castiga el uso deseado.
- **Detectar el tipo en el servidor (User-Agent, `Sec-CH-UA-Mobile`)**: igual de falsificable, y menos preciso para iPadOS y para el modo "ver versión de escritorio".
- **No distinguir y quitar el Dominó por desconexión**: elimina una señal válida en escritorio.

## Consecuencias
- El tipo es **declarativo y falsificable**: alguien puede declararse móvil para no romper nunca la racha por desconexión. Se acepta (juego social entre conocidos, sin premios); el ícono da transparencia.
- En móvil, cerrar la app o la pestaña sin tocar "Salir" no rompe la racha.
- Las laptops táctiles se clasifican como escritorio; cerrar la tapa durante un foco estricto rompe la racha después de la gracia.
- Los móviles desconectados ocupan lugar en la capacidad hasta 2 h, y la sala solo expira cuando no quedan participantes no retirados.
- El almacenamiento del token depende del tipo (ADR 0005).
- Hacen falta tests con matrices de detección y E2E con emulación de móvil.
