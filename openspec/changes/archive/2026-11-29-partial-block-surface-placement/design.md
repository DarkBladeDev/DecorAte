# Design

## Context

`PlacementTriggerListener` obtiene la posición exacta de impacto mediante `player.rayTraceBlocks(maxPlaceDistance, FluidCollisionMode.NEVER)`, que en Paper evalúa el contorno (`OUTLINE`) del bloque objetivo y entrega la coordenada real de la superficie impactada (por ejemplo `y = blockY + 0.5` en una losa inferior, `blockY + 0.1875` en una escotilla inferior cerrada o `blockY + 0.0625` en una placa de presión o alfombra).

Sin embargo, `PlacementGeometry.computePlacementPosition` actualmente ignora la coordenada normal de `hitPoint` y fija siempre el eje normal al límite exterior del cubo `1x1x1` (`supportBlock + 1.0 + offset` para `UP`/`EAST`/`SOUTH` y `supportBlock - offset` para `DOWN`/`WEST`/`NORTH`). Como resultado, `SurfacePose.exactPosition()`, la hitbox `INTERACTION` y el label `TEXT_DISPLAY` quedan flotando al nivel de un bloque completo. Ver `proposal.md` para la motivación.

## Goals / Non-Goals

**Goals:**
- Proyectar la coordenada normal desde `hitPoint` en las 6 caras (`UP`, `DOWN`, `NORTH`, `SOUTH`, `EAST`, `WEST`) respetando la geometría real de cualquier bloque no completo.
- Preservar exactamente el comportamiento existente para bloques completos, modo `SNAP` en ejes tangentes, rotación, hitbox de interacción, hover label y limpieza de `SupportBlockListener`.

**Non-Goals:**
- Reubicar o limpiar items ante cambios dinámicos de estado sin ruptura del bloque (por ejemplo, abrir una escotilla o presionar una placa de presión).
- Introducir heurísticas automáticas de `normalOffset` para modelos cúbicos 3D frente a ítems planos 2D (se mantiene bajo configuración de perfiles YAML / `config.yml`).
- Modificar `PlacementTriggerListener`, `TargetedItemLookup`, `DecorAteApi` o el esquema SQLite.

## Decisions

### 1. Proyección normal clampeada en `PlacementGeometry.computePlacementPosition`

En lugar de fijar la coordenada normal a `0.0` o `1.0`, se reemplaza por un helper `projectNormal(double worldCoord, int blockCoord, int normalDir, double offset)`:

```text
  clampedLocal = clamp(worldCoord - blockCoord, 0.0, 1.0)
  result       = blockCoord + clampedLocal + normalDir * offset
```

- **Por qué sobre `hitPoint` y no inspeccionar `Block.getBoundingBox()`**: `ray.getHitPosition()` ya proviene de la intersección exacta con el `VoxelShape` multi-caja real (incluidas escaleras, vallas, muros, losas, cofres, alfombras, placas y escotillas), mientras que `BoundingBox` simplifica formas compuestas a un único AABB y acoplaría `PlacementGeometry` (módulo puro `decorate-core`) a llamadas de mundo Bukkit.
- **Por qué clampear a `[0.0, 1.0]`**: mantiene consistencia con `projectTangent`, protege frente a imprecisiones numéricas en los bordes (`1.0000000001`) y garantiza que el punto base pertenezca a la celda `supportBlock` antes de aplicar `normalDir * offset`.
- **Alternativa descartada**: compensar `Material.isOccluding()` en el perfil fallback para ítems 3D cúbicos; se descartó para mantener el núcleo predecible y sin reglas implícitas sobre modelos visuales.

### 2. Preservación del eje normal en modo `SNAP`

En modo `SNAP`, únicamente los dos ejes tangentes utilizan `projectTangent(..., snap = true, divisions)`, mientras que el eje normal sigue usando `projectNormal(...)`. Así, una losa (`0.5`), escotilla (`0.1875`) o placa presionada (`0.03125`) nunca pierde su apoyo real por redondeo de grilla.

## Risks / Trade-offs

- [Bloques con estado dinámico (escotillas abiertas/placas presionadas) dejan items en la altura al momento de colocar] → Aceptado explícitamente en alcance; la limpieza permanece ligada a ruptura/explosión/pistón (`SupportBlockListener`).
- [Bloques 3D cúbicos con el perfil fallback por defecto (`normal_offset: 0.02`) apoyan centrados y su mitad inferior queda dentro de la superficie] → Mitigación documental/operativa mediante perfiles YAML cuando se desee apoyar bloques 3D por su base.
- [Llamadores externos o tests que pasen `hitPoint` con componente normal arbitraria en vez de sobre la superficie] → Se verifican todos los tests existentes en `decorate-core` y `decorate-paper` (todos pasan coordenadas reales de superficie como `65.0`, `0.0`, `1.0`).
