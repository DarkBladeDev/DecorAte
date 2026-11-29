# Tasks

## 1. Public API & Maven Publishing (`decorate-api`)

- [x] 1.1 Extend `PlacementProfile` with optional `@Nullable String displayItemModel` (keeping backwards-compatible 13-arg constructor) and add `PlacedItem#withSerializedItem(byte[], String)`; verify compilation and existing `DomainModelTest` assertions plus new profile/item model coverage pass.
- [x] 1.2 Add `DisplayItemTransformer` (`transform(PlacedItem, ItemStack)`) and `PlacementEligibilityHook` (`PlacementEligibilityResult`: `ALLOW`, `PASS_THROUGH`) SPI interfaces and expose `registerDisplayItemTransformer`, `registerPlacementEligibilityHook`, and `updatePlacedItem(PlacedItem)` on `DecorAteApi`.
- [x] 1.3 Configure `maven-publish` in `decorate-api/build.gradle.kts` (`dev.decorate:decorate-api`) and verify `.\gradlew.bat :decorate-api:publishToMavenLocal` succeeds cleanly.

## 2. Profile Parsing, Passthrough Eligibility & Update Path (`decorate-core`)

- [x] 2.1 Update `YamlProfileSource` to parse optional `display_item_model` from profile YAML definitions and verify parsing in `YamlProfileResolverTest`.
- [x] 2.2 Wire `PlacementEligibilityHook` evaluation into `PlacementService.tryPlace` returning `OutcomeReason.PASS_THROUGH`, implement `PlacementService.updatePlacedItem(PlacedItem)` updating registry, storage, hover cache eviction callback, and renderer broadcast, and verify both paths with unit tests in `PlacementServiceTest`.

## 3. Packet Display Transformer & Paper Wiring (`decorate-packet` & `decorate-paper`)

- [x] 3.1 Update `PacketMetadataBuilder` and `PacketEventsDisplayRenderer` to transform only the visual display `ItemStack` copy (applying `PlacementProfile.displayItemModel` and registered `DisplayItemTransformer` hooks) without mutating `PlacedItem.serializedItem()`, and verify with `PacketEventsDisplayRendererTest` / `PacketMetadataBuilderTest`.
- [x] 3.2 Update `DecorAteApiImpl`, `DecorAtePlugin`, `HoverDisplayNameController` (cache eviction on `updatePlacedItem`), and `PlacementTriggerListener` (`PASS_THROUGH` falls through uncancelled without error messages); verify with `PaperListenersTest` and full `.\gradlew.bat test` in `DecorAte`.
