# 0005. Token opaco de reconexión y su almacenamiento en el cliente

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
No hay cuentas. Un participante debe poder recargar la página o recuperarse de un corte de red sin perder su lugar, su apodo ni su rol. El anfitrión puede expulsar participantes, así que la credencial debe ser revocable. En móvil, los sistemas operativos descartan pestañas en segundo plano.

## Decisión
- Al unirse, el servidor emite un **token opaco** de 256 bits aleatorios (prefijo `pbt_`), asociado a sala y participante. El servidor guarda solo su **hash SHA-256**.
- El cliente lo envía en el `CONNECT` STOMP (`x-pomobros-token`) y en el beacon de salida.
- El token vale mientras viva la sala, salvo que se revoque por expulsión.
- Almacenamiento en el cliente bajo la clave `pomobros:room:{roomId}`:
  - **Escritorio**: `sessionStorage` (identidad por pestaña).
  - **Móvil**: `localStorage` con vencimiento a las 12 h (el TTL de la sala).

## Alternativas consideradas
- **JWT**: firma y expiración sin beneficio; igual hay que consultar el estado de la sala, y la revocación exige una lista de bloqueo.
- **Cookie**: compartida entre pestañas (impide dos participantes en un mismo navegador de escritorio) y suma consideraciones de CSRF en el handshake.
- **`localStorage` en todos los casos**: rompe la identidad por pestaña en escritorio (útil para probar y para compartir equipo).
- **`sessionStorage` en todos los casos**: en móvil se pierde si el sistema descarta la pestaña, y la persona volvería como participante nuevo mientras el anterior ocupa su apodo y su lugar.

## Consecuencias
- La revocación es trivial (un flag en el participante).
- Guardar el hash deja el modelo listo para persistir sin almacenar secretos.
- La política de almacenamiento depende del `ClientKind` (ADR 0019).
- Quien obtenga el token puede suplantar al participante en esa sala; el impacto está acotado a una sala efímera y no hay datos sensibles.
