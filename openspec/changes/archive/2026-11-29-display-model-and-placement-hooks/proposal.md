# Proposal

## Why

External plugins such as Croppy Brewery distribute items that use a 2D generated `minecraft:item_model` inside inventories (`brewery:item/*`) alongside dedicated 3D Blockbench display models (`brewery:display/*`) for world placement, and also hold custom block/station/seed items that should pass through to their native placement handlers even while a player has DecorAte placement toggled on. Currently, DecorAte renders the exact inventory `ItemStack` bytes without a visual display override and cancels `Shift + Right Click` with a rejection message when `placeable: false` is resolved.

## What Changes

- Add an optional `displayItemModel` (`display_item_model`) visual override on `PlacementProfile` (and a programmatic `DisplayItemTransformer` hook on `DecorAteApi`) applied exclusively when building virtual `ItemDisplay` metadata packets, leaving `PlacedItem.serializedItem()` untouched so pickups restore the original item stack and PDC data intact.
- Add `updatePlacedItem(PlacedItem)` on `DecorAteApi` (and `PlacedItem#withSerializedItem(...)`) so external plugins reacting to `DecorInteractEvent` can atomically update the in-memory `SpatialRegistry`, SQLite persistence, and live PacketEvents display/hover cache.
- Add a programmatic `PlacementEligibilityHook` (and `PASS_THROUGH` rejection reason in `PlacementService`) allowing external plugins to let custom blocks, seeds, or stations bypass DecorAte surface placement cleanly without cancelling the underlying `PlayerInteractEvent` or emitting a rejection error.
- Add `maven-publish` publishing configuration for `decorate-api` (matching Croppy's workflow) so downstream Paper plugins/addons can compile cleanly against `dev.decorate:decorate-api`.

## Capabilities

### New Capabilities
- *(none — extends existing rendering, profile, and placement capabilities)*

### Modified Capabilities
- `packet-display-rendering`: Render virtual `ItemDisplay` entities using a transformed display stack (`display_item_model` override or registered `DisplayItemTransformer`) without altering stored pickup bytes.
- `custom-model-profiles`: Support an optional `display_item_model` field in `PlacementProfile` and YAML profiles alongside a `DisplayItemTransformer` extension point in `DecorAteApi`.
- `surface-item-placement`: Allow registered `PlacementEligibilityHook` predicates to pass through `PlayerInteractEvent` uncancelled (`PASS_THROUGH`) for third-party custom blocks, stations, or plantable items.

## Impact

- **`decorate-api`**: Updated `PlacementProfile`, `DecorAteApi`, and new `DisplayItemTransformer` / `PlacementEligibilityHook` SPI interfaces.
- **`decorate-core`**: Updated `PlacementService`, `YamlProfileSource`, and `OutcomeReason.PASS_THROUGH` handling.
- **`decorate-packet`**: Updated `PacketEventsDisplayRenderer` and `PacketMetadataBuilder` to transform display stacks before serializing entity metadata.
- **`decorate-paper`**: Updated `PlacementTriggerListener` (leave event uncancelled and silent on `PASS_THROUGH`), `DecorAtePlugin`, and `DecorAteApiImpl`.
- **`decorate-api/build.gradle.kts`**: Added `maven-publish` publication for `decorate-api`.
