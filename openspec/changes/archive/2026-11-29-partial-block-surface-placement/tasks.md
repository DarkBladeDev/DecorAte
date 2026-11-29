# Tasks

## 1. Proyección de coordenada normal en superficies parciales

- [x] 1.1 Actualizar `PlacementGeometry.computePlacementPosition` en `decorate-core` introduciendo `projectNormal(worldCoord, blockCoord, normalDir, offset)` con clamping a `[0.0, 1.0]` para proyectar la coordenada normal desde `hitPoint` en las 6 caras (`UP`, `DOWN`, `NORTH`, `SOUTH`, `EAST`, `WEST`), y verificar que los tests existentes de `PlacementGeometryTest` siguen pasando.
- [x] 1.2 Añadir pruebas unitarias en `PlacementGeometryTest` y `PlacementServiceTest` cubriendo colocación en modo libre y `SNAP` sobre bloques parciales (losa inferior a `+0.5`, escotilla a `+0.1875`, placa de presión/alfombra a `+0.0625`, losa superior cara `DOWN` a `+0.5` y cara lateral retraída como cofre/muro), y verificar que `PlacementGeometryTest` y `PlacementServiceTest` pasan.

## 2. Verificación integral del proyecto

- [x] 2.1 Ejecutar `./gradlew test` en toda la suite multi-módulo para confirmar que todas las pruebas unitarias e integración (`decorate-api`, `decorate-core`, `decorate-hooks`, `decorate-packet`, `decorate-paper`) compilan y pasan sin regresiones.
