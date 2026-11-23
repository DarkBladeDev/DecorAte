# Design

## Context

Actualmente `decorate-api` expone `ProtectionHook` con métodos booleanos (`canPlace(Player, Location, Block)` y `canInteract(Player, PlacedItem, DecorInteractEvent.Action)`), y `PlacementService` los invoca en `tryPlace` y `handleInteraction` (ver `proposal.md` para las brechas detectadas).

En el módulo `decorate-hooks` solo existe `WorldGuardProtectionHook` (contra WorldGuard `7.0.14`), registrado en `DecorAtePlugin` durante `onLoad`/`onEnable`. Además, `ProtectionStones` administra sus claims como regiones de WorldGuard (`ProtectedRegion`), pero expone su propia API (`PSRegion`) para distinguir claims de jugadores y su bloque físico protector.

## Goals / Non-Goals

**Goals:**
- Evolucionar `ProtectionHook` para distinguir áreas protegidas vs *wilderness*, pertenencia de miembros y overrides explícitos por flag.
- Validar límites espaciales en colocación (`supportBlock` y `targetLoc`) para evitar colocaciones en caras exteriores de bloques protegidos.
- Soportar WorldGuard y ProtectionStones de forma nativa y desacoplada (cada uno opcional en runtime).
- Implementar evaluación híbrida: configuración global por acción para no-miembros (`place`, `pickup`, `rotate`, `toggle-pose`) + precedencia de flags explícitas por acción en región.
- Desacoplar `decorate.bypass.protection` de `decorate.bypass.owner` y permitir configurar si los miembros de una protección pueden editar/recoger items de otros jugadores dentro del mismo área protegida.

**Non-Goals:**
- Implementar un hook genérico basado en eventos sintéticos de Bukkit (`BlockPlaceEvent` / `PlayerInteractEvent` dummy) en esta iteración; queda fuera de alcance para evitar efectos secundarios con anti-cheats, loggers o mensajes duplicados.
- Implementar integraciones nativas para otros plugins de protección (GriefPrevention, Lands, Towny, PlotSquared) en este cambio, aunque el SPI actualizado los facilitará en el futuro.
- Restringir comandos administrativos (`/decorate clear`) o visualización pasiva (`hover-display-name`, `/decorate info`) en áreas protegidas.

## Decisions

### 1. Contrato enriquecido en `ProtectionHook` (`decorate-api`)
- **Decisión**: Introducir `ProtectionAction` (`PLACE`, `PICKUP`, `ROTATE`, `TOGGLE_POSE`) y `ProtectionResult` (o `ProtectionStatus`: `UNPROTECTED`, `MEMBER_ALLOWED`, `FLAG_ALLOWED`, `DENIED`) devueltos por `evaluatePlace(Player, Location targetLoc, Block supportBlock)` y `evaluateInteraction(Player, PlacedItem, ProtectionAction)`.
- **Alternativa considerada**: Mantener `boolean` en `ProtectionHook` y añadir una interfaz secundaria `RichProtectionHook`. Se descartó porque el proyecto está en desarrollo activo y tener un único contrato limpio en `decorate-api` evita bifurcaciones y código muerto; además `PlacementService` necesita saber si *algún* hook detectó área protegida con membresía para habilitar `PROTECTION_MEMBERS`.
- **Combinación multi-hook**:
  1. Si cualquier hook retorna `DENIED` → resultado final `DENIED` (un `DENIED` explícito nunca se ignora).
  2. Si hay `FLAG_ALLOWED` (y ningún `DENIED`) → permitido por flag explícita.
  3. Si algún hook retorna `MEMBER_ALLOWED` (y ningún `DENIED`) → el jugador pertenece al área protegida.
  4. Si todos retornan `UNPROTECTED` → *wilderness*.

### 2. Flags y evaluación en `WorldGuardProtectionHook`
- **Decisión**: Registrar 5 `StateFlag` en `onLoad` (`defaultAllow = false` o evaluación con `RegionQuery.queryState` sobre la flag):
  - `decorate-place`
  - `decorate-interact` (fallback agrupado para interacciones)
  - `decorate-pickup`
  - `decorate-rotate`
  - `decorate-pose`
- **Precedencia de evaluación en una ubicación** (cuando el jugador no tiene `sessionManager.hasBypass`):
  1. Consultar `queryState(loc, localPlayer, actionFlag)`: si `ALLOW` → `FLAG_ALLOWED`; si `DENY` → `DENIED`.
  2. Para acciones de interacción (`PICKUP`, `ROTATE`, `TOGGLE_POSE`), si la flag específica es `null`, consultar `queryState(loc, localPlayer, interactFlag)`: si `ALLOW` → `FLAG_ALLOWED`; si `DENY` → `DENIED`.
  3. Si ambas son `null` (sin definir): verificar si existe alguna región aplicable distinta de `__global__` (o si `Flags.BUILD` deniega en `__global__`):
     - Evaluar `query.testState(loc, localPlayer, Flags.BUILD)`: si `true` y hay región aplicable con membresía → `MEMBER_ALLOWED` (si es `__global__` sin restricción → `UNPROTECTED`).
     - Si `Flags.BUILD` da `false` → consultar `settings.isNonMemberActionAllowed(action)`: si `true` → `FLAG_ALLOWED` (permitido por política global del servidor al no haber `DENY`), si `false` → `DENIED`.
- **Validación de bordes**: `evaluatePlace` evalúa tanto `supportBlock.getLocation()` como `targetLoc`, tomando el resultado más restrictivo (`DENIED` > `UNPROTECTED`/`MEMBER_ALLOWED`).
- **Alternativa considerada**: Seguir usando `query.testState(loc, localPlayer, Flags.INTERACT, interactFlag)`. Descartada porque `Flags.INTERACT` suele estar en `ALLOW` en regiones públicas o claims, permitiendo robar decoraciones.

### 3. Integración nativa con `ProtectionStonesProtectionHook`
- **Decisión**: Añadir `ProtectionStones` como dependencia `compileOnly` en `decorate-hooks` y `softdepend` en `plugin.yml`. Registrar `ProtectionStonesProtectionHook` en `DecorAtePlugin` cuando `ProtectionStones` esté habilitado y `protection.providers.protectionstones` sea `true`.
- **Evaluación**:
  - Buscar `PSRegion` en `supportBlock.getLocation()` y `targetLoc` mediante `PSRegion.fromLocation(...)` (adaptado tras una interfaz `StoneRegionAdapter` para mantener testabilidad unitaria sin runtime de Bukkit/PS, igual que `WorldGuardProtectionHook.QueryAdapter`).
  - Si `protect-ps-stone-block` está habilitado y `supportBlock` coincide con la ubicación de la piedra física (`psRegion.getProtectBlock()`), retornar `DENIED` en `evaluatePlace`.
  - Si hay un `PSRegion` activo:
    - Verificar primero las flags explícitas de DecorAte en el `ProtectedRegion` subyacente (si WorldGuard está presente).
    - Verificar pertenencia (`isOwner` / `isMember`, contemplando grupos/UUIDs mediante `WorldGuard` o API de `PSRegion`). Si pertenece → `MEMBER_ALLOWED`.
    - Si no pertenece → aplicar `settings.isNonMemberActionAllowed(action)` (`FLAG_ALLOWED` si `true`, `DENIED` si `false`).
  - Si no hay `PSRegion` → `UNPROTECTED`.

### 4. Orden de evaluación en `PlacementService` y modelo de configuración
- **Orden en `handleInteraction`**:
  1. Verificar `isGlobalEnabled()` y existencia del `PlacedItem`.
  2. Si `!player.hasPermission("decorate.bypass.protection")`, evaluar hooks de protección. Si el resultado agregado es `DENIED` → rechazar con `PROTECTED_REGION` (esto garantiza que un ex-miembro expulsado de una región pierda acceso aunque sea el `ownerUuid` del ítem).
  3. Evaluar `ownershipMode`:
     - `STRICT_OWNER`: requiere `ownerUuid == player` o `decorate.bypass.owner`.
     - `PROTECTION_MEMBERS`: requiere `ownerUuid == player` o `decorate.bypass.owner` o `(resultadoProteccion == MEMBER_ALLOWED)`. En *wilderness* (`UNPROTECTED`), vuelve a exigir `ownerUuid == player` o bypass.
     - `ANYONE`: no exige autoría ni en protección ni en *wilderness* (solo respeta los hooks de protección).
- **Compatibilidad de `config.yml`**:
  - Mantener lectura de `interaction.owner-only` como fallback si `interaction.ownership-mode` no está presente (`true` → `STRICT_OWNER`, `false` → `ANYONE`), evitando romper configs existentes.
  - Nueva sección `protection` en `config.yml`:
    ```yaml
    protection:
      enabled: true
      providers:
        worldguard: true
        protectionstones: true
        protect-ps-stone-block: true
      non-member-actions:
        place: false
        pickup: false
        rotate: false
        toggle-pose: false
    ```

## Risks / Trade-offs

- **Cambio breaking en `ProtectionHook` (`decorate-api`)** → Mitigación: actualizar todas las implementaciones y tests dentro del monorepo en el mismo cambio; `DecorAteApi` expone registro interno vía `PlacementService`, con impacto acotado a integraciones SPI externas.
- **Superposición WorldGuard + ProtectionStones en la misma ubicación** → Mitigación: como `PSRegion` envuelve un `ProtectedRegion` de WorldGuard, ambos hooks pueden evaluar la misma región; al usar precedencia uniforme (`DENIED` > `FLAG_ALLOWED` > `MEMBER_ALLOWED` > `UNPROTECTED`) y consultar las flags explícitas antes que `Flags.BUILD`, no entran en conflicto y un `ALLOW` explícito sigue funcionando.
- **Disponibilidad del artefacto Maven de ProtectionStones para `compileOnly`** → Mitigación: verificar repositorio Maven (JitPack / CodeMC / local) al configurar `decorate-hooks/build.gradle.kts` o encapsular las llamadas en el adaptador de runtime verificando la versión exacta de ProtectionStones soportada.
