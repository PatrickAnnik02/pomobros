# 0020. Micro-meta con ventana configurable

- **Estado:** Aceptada
- **Fecha:** 2026-12-04

## Contexto
Escribir una micro-meta antes de cada foco aumenta el compromiso, pero no todos los grupos lo quieren, y el tiempo necesario varía. El borrador v0.1 fijaba una fase de planificación de 15–180 s.

## Decisión
- El anfitrión configura por sala `planningMs` ∈ {`0`, `30000`, `60000`, `90000`}: **sin meta**, **30 s**, **60 s** o **90 s**. Por defecto, 60 s. Solo se puede cambiar con el reloj detenido (`Idle`).
- Con `0` la fase `PLANNING` **no existe**: el reloj pasa de recreo a foco (y de `start` a foco) directamente, y los comandos de metas se rechazan con `GOALS_DISABLED`.
- Con una ventana activa, escribir la meta sigue siendo **opcional**; el foco arranca al vencer la ventana aunque nadie haya escrito. El resultado (cumplida o no) se informa durante el recreo siguiente o la planificación del próximo ciclo.

## Alternativas consideradas
- **Rango libre de duraciones**: más opciones sin valor real; complica la UI.
- **Meta obligatoria con "listo"**: alguien ausente traba al grupo.
- **Sin fase dedicada**: diluye el ritual de declarar la meta.

## Consecuencias
- La máquina de estados tiene transiciones condicionales (con y sin `PLANNING`), que se cubren en los tests.
- El comprometido se congela al empezar el foco, haya o no planificación.
- La UI del formulario de creación se reduce a un selector de cuatro opciones.
