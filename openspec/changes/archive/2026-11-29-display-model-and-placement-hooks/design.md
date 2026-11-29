# Design

## Context

See `proposal.md` for motivation. Currently:
- `PlacementProfile` (in `decorate-api`) has no visual-only model override field; `YamlProfileSource` parses profiles from YAML, and `DefaultProfileResolver` indexes `ProfileSource` entries by priority.
- `PacketEventsDisplayRenderer` creates `PacketMetadataBuilder` with a `byte[] -> ItemStack` converter (`convertSerializedItem`), so entity metadata always receives the unmodified hand item (`brewery:item/*` 2D icon).
- `PlacementService.tryPlace` only delegates to `ProtectionHook` after profile/limit checks; returning `profile.placeable() == false` causes `PlacementTriggerListener` to cancel `PlayerInteractEvent` and send `rejected.not-placeable`.
- `DecorAteApi` exposes `findPlacedItem(UUID)` but not an atomic update path through `SpatialRegistry`, `StorageProvider`, `DisplayRenderer`, and `HoverDisplayNameController`.

## Goals / Non-Goals

**Goals:**
- Separate the **rendered `ItemDisplay` stack** from the **stored pickup `ItemStack`** (`PlacedItem.serializedItem()`) using either a profile-level `display_item_model` or registered `DisplayItemTransformer` hooks.
- Allow external plugins to register `PlacementEligibilityHook` predicates that short-circuit `tryPlace` with `OutcomeReason.PASS_THROUGH`, leaving `PlayerInteractEvent` uncancelled and silent.
- Provide `DecorAteApi.updatePlacedItem(PlacedItem)` (plus `PlacedItem.withSerializedItem(byte[], String)`) for safe external state updates.
- Maintain 100% source/binary backwards compatibility for existing `PlacementProfile` constructors and YAML configs.
- Publish `decorate-api` via `maven-publish` (`publishToMavenLocal`).

**Non-Goals:**
- Supporting `display_context` resource-pack hacks inside `DecorAte` itself.
- Rewriting `DecorAte`'s protection hook semantics (`WorldGuard` / `ProtectionStones`).
- Hardcoding any Croppy or Brewery identifiers inside `DecorAte`.

## Decisions

### 1. Visual-Only Stack Transformation inside `PacketMetadataBuilder` / `PacketEventsDisplayRenderer`
- Add `DisplayItemTransformer` (`decorate-api/spi`): `ItemStack transform(PlacedItem placedItem, ItemStack displayCopy)`.
- Extend `PlacementProfile` with `@Nullable String displayItemModel` (keeping the legacy 13-arg constructor delegating with `null`).
- In `PacketMetadataBuilder#buildItemDisplayMetadata(PlacedItem, int)`: change internal converter input from `byte[]` to `PlacedItem` (keeping overload/helper compatibility) so `PacketEventsDisplayRenderer` deserializes `item.serializedItem()`, clones if needed, applies any profile `displayItemModel` (`DataComponentTypes.ITEM_MODEL`) first, then runs registered `DisplayItemTransformer` hooks in registration order before `SpigotConversionUtil.fromBukkitItemStack(...)`.
- **Alternative considered**: Mutating `item.serializedItem()` on `DecorPlaceEvent` — rejected because `PlacedItem` would then return the 3D display item instead of the inventory item on pickup.

### 2. Pre-Placement `PlacementEligibilityHook` with `OutcomeReason.PASS_THROUGH`
- Add `PlacementEligibilityHook` (`decorate-api/spi`): `PlacementEligibilityResult evaluate(Player player, Block supportBlock, BlockFace face, ItemStack itemStack)` returning `ALLOW` or `PASS_THROUGH` (optional `REJECT` unused by default).
- Evaluate registered eligibility hooks at the start of `PlacementService.tryPlace` (right after `globalEnabled`/`playerEnabled`/non-air checks, before profile resolution or `BLOCK_LIMIT_REACHED`).
- When any hook returns `PASS_THROUGH`, return `PlaceOutcome.rejected(OutcomeReason.PASS_THROUGH)`, which falls into `PlacementTriggerListener`'s `default -> {}` branch so the event remains uncancelled and silent.
- **Alternative considered**: Listening at `EventPriority.LOWEST` in external plugins to call `setCancelled(true)` — rejected because `PlacementTriggerListener` has `ignoreCancelled = true`, which would cancel Croppy's own `PlayerInteractEvent` and break station block placement.

### 3. Atomic `updatePlacedItem(PlacedItem)` on `DecorAteApi`
- Add `boolean updatePlacedItem(PlacedItem updated)` to `DecorAteApi` and delegate to `PlacementService.updatePlacedItem(PlacedItem)`, which checks `registry.findById(updated.id()).isPresent()`, updates `registry.put(updated)`, calls `storage.save(updated)`, evicts `HoverDisplayNameController` cache (via `DecorUpdate` callback or cache-check comparing serialized bytes/etag), and calls `renderer.broadcastUpdate(updated)`.

### 4. `maven-publish` in `decorate-api/build.gradle.kts`
- Configure `maven-publish` with `from(components["java"])` under `dev.decorate:decorate-api:${project.version}` (`0.5.0`) so `Croppy-addons` can resolve it via `mavenLocal()` or Gradle `includeBuild`.

## Risks / Trade-offs

- [Profile `display_item_model` pointing to missing client asset] → Mitigation: `DisplayItemTransformer` in callers checks asset existence, and `DecorAte` simply applies non-blank valid `Key` strings inside a safe `try/catch` when setting `DataComponentTypes.ITEM_MODEL`.
- [Hover display name cache stale after `updatePlacedItem`] → Mitigation: Evict the item UUID from `HoverDisplayNameController` whenever `PlacementService.updatePlacedItem` runs (via registered callback/listener).
- [Compatibility breakage on `PlacementProfile` record canonical constructor] → Mitigation: Provide an auxiliary 13-arg constructor passing `null` for `displayItemModel` and ensure `YamlProfileSource` defaults missing `display_item_model` to `null`.
