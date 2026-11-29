# Proposal

## Why

Al colocar items sobre bloques no completos (como losas inferiores, placas de presión, escotillas cerradas, alfombras, escaleras o cofres), el item aparece flotando en el aire a la altura de un bloque sólido completo (`+1.0` o `0.0` respecto al bloque de soporte) porque el cálculo de posición descarta la coordenada normal real obtenida por el raycast. Respetar la coordenada normal impactada permite que los items se apoyen sobre la superficie visual real de cualquier bloque parcial en sus seis caras sin alterar el comportamiento actual de limpieza del bloque de soporte.

## What Changes

- Actualizar el cálculo de posición de colocación (`PlacementGeometry.computePlacementPosition`) para proyectar también el eje normal a partir del punto de impacto del raycast (`hitPoint`), sujeto al rango `[0.0, 1.0]` del bloque de soporte y sumando `normalOffset` en la dirección de la normal de la cara (`UP`, `DOWN`, `NORTH`, `SOUTH`, `EAST`, `WEST`).
- Mantener sin cambios el comportamiento del modo `SNAP` (cuantizando únicamente los ejes tangentes a la cara y conservando la normal sobre la superficie real) y la limpieza del bloque soporte ante ruptura, explosión o movimiento por pistón.
- Añadir pruebas unitarias que verifiquen la colocación continua y con `SNAP` sobre bloques parciales (losas, placas de presión, escotillas, alfombras y caras laterales/inferiores no completas).

## Capabilities

### New Capabilities
<!-- Ninguna: el comportamiento pertenece a la capacidad existente surface-item-placement -->

### Modified Capabilities
- `surface-item-placement`: Asegurar que el posicionamiento sobre cualquier cara de bloque utilice la superficie real impactada por el raycast también en bloques no completos, tanto en modo libre como en modo `SNAP`.

## Impact

- **`decorate-core`**: `PlacementGeometry.computePlacementPosition` y pruebas unitarias en `PlacementGeometryTest` y `PlacementServiceTest`.
- **`decorate-paper`**: Sin cambios requeridos en `PlacementTriggerListener`, `TargetedItemLookup` ni `SupportBlockListener` (el raycast ya entrega la posición exacta sobre la forma del bloque y el `BlockCoordinate` de soporte se mantiene por celda entera).
- **`decorate-api` / `decorate-packet`**: Sin cambios incompatibles; `computeInteractionAnchor` y `computeHoverLabelPosition` derivan automáticamente de `exactPosition`.
