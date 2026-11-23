# protectionstones-protection Specification

## Purpose
Integra DecorAte con ProtectionStones para detectar claims activos en las ubicaciones de colocación e interacción, restringir acciones a jugadores que no pertenezcan al claim, proteger el bloque físico de la piedra de protección y respetar flags explícitas de DecorAte.

## Requirements

### Requirement: Detección de claims de ProtectionStones y pertenencia
The system SHALL integrate with ProtectionStones when installed and enabled to detect claims covering either the supporting block or exact placement/item location, and SHALL verify whether the acting player is an owner or member of the claim before permitting placement or item interaction.

#### Scenario: No miembro bloqueado al colocar en un claim de ProtectionStones
- **WHEN** un jugador que no es owner ni member de un claim de ProtectionStones intenta colocar un item dentro del claim o sobre la cara exterior de un bloque perteneciente al claim
- **THEN** el sistema deniega la colocación sin consumir el item y notifica al jugador con el mensaje de zona protegida

#### Scenario: No miembro bloqueado al interactuar con decoraciones en un claim de ProtectionStones
- **WHEN** un jugador que no es owner ni member de un claim de ProtectionStones intenta recoger, rotar o cambiar la pose de un item colocado dentro del claim
- **THEN** el sistema deniega la acción, mantiene intacto el item colocado y notifica al jugador con el mensaje de zona protegida

#### Scenario: Miembro autorizado dentro del claim
- **WHEN** un jugador que es owner o member del claim de ProtectionStones coloca un item dentro del claim o interactúa con uno existente según las reglas de propiedad configuradas
- **THEN** el sistema permite la operación normalmente

#### Scenario: Ejecución sin ProtectionStones instalado
- **WHEN** ProtectionStones no está presente en el servidor
- **THEN** el plugin inicia con normalidad desactivando únicamente el hook de ProtectionStones sin errores ni dependencias rotas

### Requirement: Protección del bloque físico de la piedra de ProtectionStones
The system SHALL block placing decorations directly onto a ProtectionStones protection stone block by default, configurable via `protection.providers.protect-ps-stone-block`.

#### Scenario: Intento de colocar decoración sobre el bloque de la piedra de protección
- **WHEN** `protection.providers.protect-ps-stone-block` está habilitado (valor por defecto `true`) y cualquier jugador sin bypass intenta colocar un item tomando como bloque de soporte la piedra física de ProtectionStones
- **THEN** el sistema cancela la colocación sin consumir el item y notifica al jugador que la zona está protegida

### Requirement: Overrides mediante flags de DecorAte en claims de ProtectionStones
The system SHALL honor explicit DecorAte region flags configured on a ProtectionStones claim's underlying region (`ALLOW` or `DENY`) with higher precedence than default non-member restrictions.

#### Scenario: Flag explícita habilita una acción específica para no miembros en un claim
- **WHEN** un claim de ProtectionStones tiene configurada explícitamente la flag de DecorAte correspondiente en `ALLOW` (por ejemplo para rotar o colocar) y `non-member-actions` la bloquea por defecto
- **THEN** el sistema permite esa acción para jugadores no pertenecientes al claim, manteniendo bloqueadas las demás acciones no habilitadas por flag
