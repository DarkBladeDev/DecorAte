# Spec Delta

## ADDED Requirements

### Requirement: Override de modelo visual solo para el display virtual
El sistema SHALL permitir aplicar un override de `minecraft:item_model` (vía `PlacementProfile` o un `DisplayItemTransformer` registrado en `DecorAteApi`) exclusivamente sobre el ítem enviado en los paquetes del `ItemDisplay` virtual, sin modificar el payload serializado del `PlacedItem` ni el ítem devuelto al recogerlo.

#### Scenario: Ítem con variante visual 3D dedicada para display
- **WHEN** un jugador coloca un ítem cuyo perfil o transformador define un modelo de display alterno (por ejemplo `brewery:display/wine_in_glass` frente a `brewery:item/wine_in_glass` en inventario)
- **THEN** el `ItemDisplay` virtual renderiza el modelo alterno en el mundo y, al recogerlo, el jugador recibe exactamente el ítem original con su `item_model` y metadatos intactos

#### Scenario: Actualización en vivo de ítem colocado
- **WHEN** el ítem colocado se actualiza vía `DecorAteApi.updatePlacedItem` o rotación/cambio de pose y se difunde mediante `DisplayRenderer.broadcastUpdate`
- **THEN** los paquetes de metadatos del `ItemDisplay` vuelven a aplicar el transformador visual sobre la nueva carga serializada, la caché de hover display name refleja el nuevo nombre y la base/registro espacial persisten el cambio
