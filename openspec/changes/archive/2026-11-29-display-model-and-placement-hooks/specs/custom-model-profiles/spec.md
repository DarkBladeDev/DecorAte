# Spec Delta

## ADDED Requirements

### Requirement: Campo opcional display_item_model y transformador en API
El sistema SHALL soportar un campo opcional `display_item_model` en `PlacementProfile` y en los perfiles YAML, así como el registro de `DisplayItemTransformer` en `DecorAteApi`, preservando compatibilidad hacia atrás cuando ambos estén ausentes.

#### Scenario: Perfil YAML con display_item_model configurado
- **WHEN** un perfil YAML define `display_item_model: "brewery:display/wine_small"` y un ítem coincide con dicho perfil
- **THEN** `PlacementProfile` expone dicho modelo de display y el renderizador de paquetes sustituye únicamente el `ITEM_MODEL` del display virtual

#### Scenario: Registro programático de ProfileSource y DisplayItemTransformer
- **WHEN** un plugin externo registra un `ProfileSource` y un `DisplayItemTransformer` mediante `DecorAteApi`
- **THEN** el resolutor evalúa los perfiles externos por prioridad junto con los YAML y preserva el transformador entre recargas de perfiles
