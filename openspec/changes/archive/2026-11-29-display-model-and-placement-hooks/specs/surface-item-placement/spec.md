# Spec Delta

## ADDED Requirements

### Requirement: Passthrough programático para ítems gestionados por plugins externos
El sistema SHALL permitir que plugins externos registren un `PlacementEligibilityHook` en `DecorAteApi` para indicar que un ítem o bloque de interacción debe omitir la colocación decorativa (`PASS_THROUGH`), dejando `PlayerInteractEvent` sin cancelar y sin emitir mensajes de rechazo.

#### Scenario: Ítem externo con passthrough evita cancelar colocación nativa
- **WHEN** un jugador con `/decorate toggle` activo hace `Shift + Clic derecho` sobre un bloque sosteniendo un ítem rechazado con `PASS_THROUGH` por un `PlacementEligibilityHook` registrado
- **THEN** `DecorAte` ignora el trigger sin cancelar el evento ni enviar mensajes de error, permitiendo que el plugin externo o Minecraft ejecuten su colocación normal

#### Scenario: Ítem decorativo normal continúa validándose con normalidad
- **WHEN** ningún `PlacementEligibilityHook` devuelve `PASS_THROUGH` para el ítem sostenido
- **THEN** `PlacementService` ejecuta la resolución de perfil, límites, protecciones y `DecorPlaceEvent` de forma estándar
