# Tasks

## 1. API de Protección y Configuración Base

- [x] 1.1 Actualizar `ProtectionHook` en `decorate-api` incorporando `ProtectionAction` (`PLACE`, `PICKUP`, `ROTATE`, `TOGGLE_POSE`) y `ProtectionStatus` (`UNPROTECTED`, `MEMBER_ALLOWED`, `FLAG_ALLOWED`, `DENIED`), y verificar que `:decorate-api:test` compila y pasa.
- [x] 1.2 Extender `DecorateSettings`, `DecorAteConfigLoader`, `config.yml` y `plugin.yml` con la sección `protection` (`enabled`, `providers.worldguard`, `providers.protectionstones`, `providers.protect-ps-stone-block`, `non-member-actions`), `interaction.ownership-mode` (con fallback a `interaction.owner-only`), `softdepend: ProtectionStones` y permiso `decorate.bypass.protection`; verificar con tests unitarios en `:decorate-paper:test` de carga y compatibilidad hacia atrás.

## 2. Orquestación en `PlacementService`

- [x] 2.1 Actualizar `PlacementService` para evaluar todos los `ProtectionHook` con precedencia (`DENIED` > `FLAG_ALLOWED` > `MEMBER_ALLOWED` > `UNPROTECTED`), respetar `decorate.bypass.protection`, validar protección antes que autoría en `handleInteraction` y aplicar `ownership-mode` (`STRICT_OWNER`, `PROTECTION_MEMBERS`, `ANYONE`) diferenciando *wilderness* de área protegida; verificar mediante tests unitarios en `PlacementServiceTest` cubriendo miembros, no-miembros, ex-miembros expulsados, bypass y *wilderness*.

## 3. Hook de WorldGuard con Flags por Acción y Bordes

- [x] 3.1 Actualizar `WorldGuardProtectionHook` para registrar las 5 flags (`decorate-place`, `decorate-interact`, `decorate-pickup`, `decorate-rotate`, `decorate-pose`), aplicar precedencia (`flag específica` > `decorate-interact` > `Flags.BUILD`/membresía + `non-member-actions`), validar `supportBlock` y `targetLoc` en colocación, y verificar todos los escenarios mediante tests unitarios en `WorldGuardProtectionHookTest`.

## 4. Hook Nativo de ProtectionStones

- [x] 4.1 Añadir la dependencia `compileOnly` de ProtectionStones en `decorate-hooks/build.gradle.kts` (y catálogo de versiones si corresponde) y verificar que `./gradlew :decorate-hooks:compileJava` resuelve correctamente el artefacto.
- [x] 4.2 Implementar `ProtectionStonesProtectionHook` con `StoneRegionAdapter` para detectar `PSRegion` en `supportBlock` y `targetLoc`, validar `owner`/`member`, bloquear la colocación sobre el bloque físico de la piedra según `protect-ps-stone-block` y respetar overrides de flags explícitas de DecorAte; verificar con tests unitarios en `ProtectionStonesProtectionHookTest`.
- [x] 4.3 Registrar condicionalmente `WorldGuardProtectionHook` y `ProtectionStonesProtectionHook` en `DecorAtePlugin` según plugins activos y toggles de `config.yml` (incluyendo recarga de ajustes en `/decorate reload`), y verificar con `./gradlew test`.

## 5. Verificación Integral

- [x] 5.1 Ejecutar `./gradlew check` en todo el proyecto multi-módulo para confirmar compilación, tests y empaquetado sin regresiones.
