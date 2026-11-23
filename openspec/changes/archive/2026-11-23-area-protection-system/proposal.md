# Proposal

## Why

La integración de protección actual de `DecorAte` solo cubre WorldGuard con un contrato booleano (`ProtectionHook`) que no distingue entre zonas sin protección (*wilderness*) y regiones protegidas, solo valida `targetLoc` en colocación (dejando bordes vulnerables respecto al `supportBlock`) y consulta `Flags.INTERACT` para interacciones, lo que permite recoger o editar decoraciones ajenas en regiones donde `interact: allow` está habilitado. Además, no existe soporte dedicado para ProtectionStones, las acciones para no-miembros no son configurables por tipo de acción y `owner-only` bloquea antes que los hooks impidiendo que miembros de una misma protección interactúen con decoraciones compartidas.

## What Changes

- **Contrato `ProtectionHook` enriquecido (BREAKING en SPI `decorate-api`)**: reemplazar los retornos `boolean` por un resultado estructurado que distinga área sin protección, acceso de miembro, permiso explícito por flag y denegación, pasando `supportBlock` y `targetLoc` en colocación y la acción granular en interacción.
- **Mejoras en WorldGuard**: registrar flags granulares por acción (`decorate-pickup`, `decorate-rotate`, `decorate-pose`) además de `decorate-place` y `decorate-interact`; evaluar overrides explícitos (`ALLOW`/`DENY`) con precedencia sobre la verificación de membresía/`BUILD` cuando no están definidas.
- **Soporte nativo de ProtectionStones**: nuevo hook que detecta `PSRegion` en `supportBlock` y `targetLoc`, valida pertenencia (`owner`/`member`), respeta overrides de flags de DecorAte en la región WorldGuard subyacente y bloquea por defecto colocar decoraciones sobre el bloque físico de la piedra de protección.
- **Reglas híbridas configurables y bypass**: agregar en `config.yml` `protection.non-member-actions` (`place`, `pickup`, `rotate`, `toggle-pose` en `false` por defecto), `protection.providers` / `protect-ps-stone-block`, modo de propiedad configurable para miembros de una protección (`STRICT_OWNER`, `PROTECTION_MEMBERS`, `ANYONE`) manteniendo `owner-only` en *wilderness*, y el permiso `decorate.bypass.protection`.

## Capabilities

### New Capabilities
- `protectionstones-protection`: Detección de regiones de ProtectionStones, verificación de pertenencia (`owner`/`member`), protección del bloque físico de la piedra por defecto y respeto de flags explícitas de DecorAte.

### Modified Capabilities
- `worldguard-protection`: Evolución del SPI `ProtectionHook` para distinguir áreas protegidas vs *wilderness* y bordes (`supportBlock` + `targetLoc`), incorporación de flags granulares por acción (`decorate-pickup`, `decorate-rotate`, `decorate-pose`), corrección de evaluación por defecto con `Flags.BUILD`, configuración híbrida de acciones para no-miembros, modo de propiedad para miembros de protección y permiso `decorate.bypass.protection`.

## Impact

- `decorate-api`: `ProtectionHook` (y nuevos tipos de resultado de evaluación en `dev.decorate.api.spi`).
- `decorate-core`: `PlacementService`, `DecorateSettings` y pruebas unitarias de colocación/interacción.
- `decorate-hooks`: `WorldGuardProtectionHook`, nuevo `ProtectionStonesProtectionHook` y dependencia `compileOnly` de ProtectionStones en `decorate-hooks/build.gradle.kts`.
- `decorate-paper`: `DecorAtePlugin` (`softdepend` y registro del hook), `DecorAteConfigLoader`, `config.yml` y `plugin.yml`.
