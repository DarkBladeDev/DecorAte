# worldguard-protection Specification

## Purpose
Asegura que la colocación y edición de items respete los permisos de zona y eventos cancelables del ecosistema Paper/Bukkit, integrando una interfaz extensible de protección con soporte incluido para WorldGuard.

## Requirements

### Requirement: Eventos cancelables y hooks extensibles de protección
The system SHALL emit cancellable domain events before placing, rotating/editing, or removing an item, and SHALL evaluate all registered protection hooks before mutating state, distinguishing unprotected areas (wilderness), protected areas where the player is a member or explicitly permitted, and protected areas where the player lacks access.

#### Scenario: Cancelación por evento o hook externo
- **WHEN** un listener externo cancela el evento de colocación o interacción, o un hook de protección deniega la acción en esa ubicación
- **THEN** el sistema aborta la operación, mantiene el estado previo sin cambios y no modifica el inventario del jugador

#### Scenario: Validación de bordes entre bloque de soporte y posición exacta
- **WHEN** un jugador intenta colocar un item sobre la cara de un bloque donde el bloque de soporte o la posición exacta resultante cae dentro de un área protegida a la que el jugador no pertenece
- **THEN** el sistema evalúa ambas ubicaciones contra los hooks de protección y deniega la colocación si cualquiera de las dos está restringida

#### Scenario: Colocación e interacción en área sin protección (wilderness)
- **WHEN** ningún hook de protección reporta un área protegida ni deniega la acción en la ubicación objetivo
- **THEN** el sistema permite la colocación normalmente y aplica la regla configurada de propietario del item para las interacciones

### Requirement: Integración nativa con WorldGuard
The system SHALL integrate with WorldGuard when present by registering custom action flags (`decorate-place`, `decorate-interact`, `decorate-pickup`, `decorate-rotate`, `decorate-pose`) during plugin load and evaluating explicit flag states with precedence over default membership/build checks before allowing placement or item interaction.

#### Scenario: Registro temprano de flags custom de WorldGuard
- **WHEN** WorldGuard está instalado en el servidor y el plugin ejecuta su fase de carga previa a `onEnable`
- **THEN** las flags custom de DecorAte (`decorate-place`, `decorate-interact`, `decorate-pickup`, `decorate-rotate`, `decorate-pose`) quedan registradas en el registro de flags de WorldGuard sin errores de registro tardío

#### Scenario: Bloqueo en región protegida de WorldGuard
- **WHEN** un jugador que no pertenece a una región de WorldGuard (incluso si la región tiene `interact` en `ALLOW` para puertas o botones) intenta colocar, recoger, rotar o cambiar la pose de un item sin una flag explícita de DecorAte en `ALLOW`
- **THEN** el sistema deniega la acción y notifica al jugador que no tiene permisos en esa zona

#### Scenario: Precedencia de flag granular por acción sobre flag general y membresía
- **WHEN** una región de WorldGuard tiene definida explícitamente una flag por acción (por ejemplo `decorate-rotate: ALLOW` o `decorate-pickup: DENY`)
- **THEN** el sistema aplica primero la flag específica de la acción, luego `decorate-interact` (para pickup/rotate/pose) si la específica no está definida, y finalmente las reglas de construcción/membresía y configuración por defecto

#### Scenario: Ejecución sin WorldGuard instalado
- **WHEN** WorldGuard no está presente en el servidor
- **THEN** el plugin inicia con normalidad desactivando únicamente el hook de WorldGuard sin errores ni dependencias rotas

### Requirement: Política híbrida de acciones para no miembros y modo de propiedad en protecciones
The system SHALL support configuring default per-action permissions for non-members inside protected areas (`protection.non-member-actions` for `place`, `pickup`, `rotate`, and `toggle-pose`, all defaulting to `false`), a configurable ownership policy for members of a protected area (`STRICT_OWNER`, `PROTECTION_MEMBERS`, or `ANYONE`), and a dedicated protection bypass permission (`decorate.bypass.protection`).

#### Scenario: Acción permitida globalmente a no miembros por configuración cuando no hay flag en contra
- **WHEN** el servidor configura una acción en `protection.non-member-actions` como `true` (por ejemplo `rotate: true`) y la región protegida no define una flag explícita en `DENY`
- **THEN** los jugadores que no pertenecen a la protección pueden ejecutar esa acción mientras las acciones configuradas en `false` siguen bloqueadas

#### Scenario: Miembro de una protección interactúa según el modo de propiedad
- **WHEN** un jugador que pertenece a un área protegida intenta interactuar con un item colocado por otro jugador dentro de esa misma protección
- **THEN** el sistema permite la interacción cuando el modo de propiedad está configurado en `PROTECTION_MEMBERS` (o `ANYONE`) y la bloquea como `not-owner` cuando está en `STRICT_OWNER`

#### Scenario: Ex-miembro pierde acceso aunque sea el dueño original del item
- **WHEN** el creador original de un item colocado es removido de la protección que cubre ese item e intenta recogerlo o editarlo
- **THEN** el sistema evalúa primero la protección del área y deniega la acción con el mensaje de zona protegida

#### Scenario: Bypass de protección mediante permiso
- **WHEN** un jugador cuenta con el permiso `decorate.bypass.protection`
- **THEN** el sistema omite las restricciones de los hooks de protección y evalúa únicamente las reglas de propiedad del item y permisos propios de DecorAte
