package dev.decorate.core.service;

import dev.decorate.api.event.DecorInteractEvent;
import dev.decorate.api.model.BlockCoordinate;
import dev.decorate.api.model.ChunkCoordinate;
import dev.decorate.api.model.ItemInspection;
import dev.decorate.api.model.PlacedItem;
import dev.decorate.api.model.PlacementProfile;
import dev.decorate.api.model.PoseMode;
import dev.decorate.api.model.Vec3d;
import dev.decorate.api.spi.DisplayRenderer;
import dev.decorate.api.spi.PlacementProfileResolver;
import dev.decorate.api.spi.ProfileMatcher;
import dev.decorate.api.spi.ProfileSource;
import dev.decorate.api.spi.ProtectionAction;
import dev.decorate.api.spi.ProtectionHook;
import dev.decorate.api.spi.ProtectionStatus;
import dev.decorate.api.spi.StorageProvider;
import dev.decorate.core.config.DecorateSettings;
import dev.decorate.core.config.OwnershipMode;
import dev.decorate.core.config.ProtectionSettings;
import dev.decorate.core.profile.DefaultProfileResolver;
import dev.decorate.core.registry.SpatialRegistry;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlacementServiceTest {

    private SpatialRegistry registry;
    private StorageProvider storage;
    private DisplayRenderer renderer;
    private DefaultProfileResolver profileResolver;
    private PlacementService service;
    private World world;
    private Block supportBlock;

    @BeforeEach
    void setUp() {
        registry = new SpatialRegistry();
        storage = mock(StorageProvider.class);
        when(storage.save(any())).thenReturn(CompletableFuture.completedFuture(null));
        when(storage.delete(any())).thenReturn(CompletableFuture.completedFuture(null));
        renderer = mock(DisplayRenderer.class);
        profileResolver = new DefaultProfileResolver();

        ItemStackCodec dummyCodec = new ItemStackCodec() {
            @Override
            public byte[] serialize(ItemStack stack) {
                return new byte[] {1, 2, 3};
            }

            @Override
            public ItemStack deserialize(byte[] bytes) {
                return mockItem(Material.PAPER, 1);
            }
        };

        service = new PlacementService(
                registry,
                storage,
                renderer,
                profileResolver,
                DecorateSettings.DEFAULTS,
                dummyCodec,
                event -> {}
        );

        world = mock(World.class);
        when(world.getName()).thenReturn("world");
        supportBlock = mock(Block.class);
        when(supportBlock.getWorld()).thenReturn(world);
        when(supportBlock.getX()).thenReturn(10);
        when(supportBlock.getY()).thenReturn(64);
        when(supportBlock.getZ()).thenReturn(20);
    }

    @Test
    void allowsMultipleItemsPerBlockAndTracksSurvivalConsumeAndPickup() {
        Player player = mockPlayer(UUID.randomUUID(), "Steve", GameMode.SURVIVAL);
        service.setPlayerPlacementEnabled(player.getUniqueId(), true);
        ItemStack stack = mockItem(Material.PAPER, 3);

        var first = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.2, 65.0, 20.2), stack);
        var second = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.8, 65.0, 20.8), stack);

        assertTrue(first.accepted());
        assertTrue(second.accepted());
        assertEquals(1, stack.getAmount());
        assertEquals(2, registry.countBySupportBlock(new BlockCoordinate("world", 10, 64, 20)));
        verify(renderer, times(2)).broadcastSpawn(any());

        // Rotate and toggle pose
        UUID id = first.placedItem().id();
        var rotated = service.handleInteraction(player, id, DecorInteractEvent.Action.ROTATE);
        assertTrue(rotated.accepted());
        assertEquals(225.0f, rotated.item().pose().yawDegrees(), 0.01f); // 180 + 45

        var toggled = service.handleInteraction(player, id, DecorInteractEvent.Action.TOGGLE_POSE);
        assertTrue(toggled.accepted());
        assertEquals(PoseMode.UPRIGHT, toggled.item().pose().poseMode());

        // Pickup returns 1 item in Survival
        var picked = service.handleInteraction(player, id, DecorInteractEvent.Action.PICKUP);
        assertTrue(picked.accepted());
        assertNotNull(picked.returnedItem());
        assertEquals(1, registry.countBySupportBlock(new BlockCoordinate("world", 10, 64, 20)));
        verify(renderer).broadcastDestroy(id);
    }

    @Test
    void creativeModeDoesNotConsumeAndDoesNotDropByDefault() {
        Player creativePlayer = mockPlayer(UUID.randomUUID(), "Builder", GameMode.CREATIVE);
        service.setPlayerPlacementEnabled(creativePlayer.getUniqueId(), true);
        ItemStack stack = mockItem(Material.PAPER, 1);

        var placed = service.tryPlace(creativePlayer, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertTrue(placed.accepted());
        verify(stack, times(0)).setAmount(0);

        Player survivalPlayer = mockPlayer(placed.placedItem().ownerUuid(), "Builder", GameMode.SURVIVAL);
        var picked = service.handleInteraction(survivalPlayer, placed.placedItem().id(), DecorInteractEvent.Action.PICKUP);
        assertTrue(picked.accepted());
        assertNull(picked.returnedItem());
    }

    @Test
    void protectionHookBlocksPlacementAndSupportBlockRemovalCleansUp() {
        UUID owner = UUID.randomUUID();
        Player player = mockPlayer(owner, "Alex", GameMode.SURVIVAL);
        service.setPlayerPlacementEnabled(owner, true);
        ItemStack stack = mockItem(Material.PAPER, 2);

        var ok = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertTrue(ok.accepted());

        // Auto-cleanup when support block breaks
        List<PlacementService.RemovedDrop> drops = service.handleSupportBlockRemoved(new BlockCoordinate("world", 10, 64, 20));
        assertEquals(1, drops.size());
        assertNotNull(drops.getFirst().dropStack());
        assertEquals(0, registry.countByChunk(new ChunkCoordinate("world", 0, 1)));

        // Protection hook blocks placement
        service.registerProtectionHook(new ProtectionHook() {
            @Override
            public String name() {
                return "DenyHook";
            }

            @Override
            public ProtectionStatus evaluatePlace(Player p, Location location, Block block) {
                return ProtectionStatus.DENIED;
            }

            @Override
            public ProtectionStatus evaluateInteraction(Player p, PlacedItem item, ProtectionAction action) {
                return ProtectionStatus.DENIED;
            }
        });

        var denied = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertFalse(denied.accepted());
        assertEquals(PlacementService.OutcomeReason.PROTECTED_REGION, denied.reason());
    }

    @Test
    void enforcesOwnershipModesProtectionPrecedenceEvictedOwnerAndBypass() {
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();
        Player owner = mockPlayer(ownerId, "Owner", GameMode.SURVIVAL);
        Player member = mockPlayer(memberId, "Member", GameMode.SURVIVAL);
        Player visitor = mockPlayer(visitorId, "Visitor", GameMode.SURVIVAL);

        service.setPlayerPlacementEnabled(ownerId, true);
        service.setPlayerPlacementEnabled(memberId, true);
        service.setPlayerPlacementEnabled(visitorId, true);

        // Track mutable membership for the test claim
        Set<UUID> regionMembers = new java.util.HashSet<>(Set.of(ownerId, memberId));
        java.util.concurrent.atomic.AtomicBoolean claimActive = new java.util.concurrent.atomic.AtomicBoolean(true);
        java.util.concurrent.atomic.AtomicBoolean visitorFlagAllow = new java.util.concurrent.atomic.AtomicBoolean(false);

        service.registerProtectionHook(new ProtectionHook() {
            @Override
            public String name() {
                return "TestClaim";
            }

            @Override
            public ProtectionStatus evaluatePlace(Player p, Location location, Block block) {
                if (!claimActive.get()) {
                    return ProtectionStatus.UNPROTECTED;
                }
                if (regionMembers.contains(p.getUniqueId())) {
                    return ProtectionStatus.MEMBER_ALLOWED;
                }
                return visitorFlagAllow.get() ? ProtectionStatus.FLAG_ALLOWED : ProtectionStatus.DENIED;
            }

            @Override
            public ProtectionStatus evaluateInteraction(Player p, PlacedItem item, ProtectionAction action) {
                if (!claimActive.get()) {
                    return ProtectionStatus.UNPROTECTED;
                }
                if (regionMembers.contains(p.getUniqueId())) {
                    return ProtectionStatus.MEMBER_ALLOWED;
                }
                return visitorFlagAllow.get() ? ProtectionStatus.FLAG_ALLOWED : ProtectionStatus.DENIED;
            }
        });

        // Owner places an item inside the claim
        ItemStack stack = mockItem(Material.PAPER, 3);
        var placed = service.tryPlace(owner, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertTrue(placed.accepted());
        UUID itemId = placed.placedItem().id();

        // Visitor is blocked from placing and interacting
        assertEquals(PlacementService.OutcomeReason.PROTECTED_REGION,
                service.tryPlace(visitor, supportBlock, BlockFace.UP, new Vec3d(10.2, 65.0, 20.2), stack).reason());
        assertEquals(PlacementService.OutcomeReason.PROTECTED_REGION,
                service.handleInteraction(visitor, itemId, DecorInteractEvent.Action.ROTATE).reason());

        // Under STRICT_OWNER, even a claim member cannot interact with owner's item
        assertEquals(PlacementService.OutcomeReason.NOT_OWNER,
                service.handleInteraction(member, itemId, DecorInteractEvent.Action.ROTATE).reason());

        // Switch to PROTECTION_MEMBERS: member can now rotate, visitor with FLAG_ALLOWED still blocked by ownership
        service.updateSettings(withOwnershipMode(OwnershipMode.PROTECTION_MEMBERS));
        assertTrue(service.handleInteraction(member, itemId, DecorInteractEvent.Action.ROTATE).accepted());

        visitorFlagAllow.set(true);
        assertEquals(PlacementService.OutcomeReason.NOT_OWNER,
                service.handleInteraction(visitor, itemId, DecorInteractEvent.Action.ROTATE).reason());

        // Under ANYONE, visitor with FLAG_ALLOWED can rotate
        service.updateSettings(withOwnershipMode(OwnershipMode.ANYONE));
        assertTrue(service.handleInteraction(visitor, itemId, DecorInteractEvent.Action.ROTATE).accepted());

        // In wilderness (UNPROTECTED), PROTECTION_MEMBERS falls back to owner-only
        service.updateSettings(withOwnershipMode(OwnershipMode.PROTECTION_MEMBERS));
        claimActive.set(false);
        assertEquals(PlacementService.OutcomeReason.NOT_OWNER,
                service.handleInteraction(member, itemId, DecorInteractEvent.Action.ROTATE).reason());

        // Re-enable claim and evict the original owner: protection runs before authorship -> PROTECTED_REGION
        claimActive.set(true);
        visitorFlagAllow.set(false);
        regionMembers.remove(ownerId);
        assertEquals(PlacementService.OutcomeReason.PROTECTED_REGION,
                service.handleInteraction(owner, itemId, DecorInteractEvent.Action.PICKUP).reason());

        // Player with decorate.bypass.protection bypasses protection hooks (still respects ownership rule)
        Player adminNonOwner = mockPlayer(UUID.randomUUID(), "Mod", GameMode.SURVIVAL);
        when(adminNonOwner.hasPermission(PlacementService.PERMISSION_BYPASS_PROTECTION)).thenReturn(true);
        service.updateSettings(withOwnershipMode(OwnershipMode.STRICT_OWNER));
        assertEquals(PlacementService.OutcomeReason.NOT_OWNER,
                service.handleInteraction(adminNonOwner, itemId, DecorInteractEvent.Action.ROTATE).reason());

        when(owner.hasPermission(PlacementService.PERMISSION_BYPASS_PROTECTION)).thenReturn(true);
        assertTrue(service.handleInteraction(owner, itemId, DecorInteractEvent.Action.PICKUP).accepted());
    }

    private static DecorateSettings withOwnershipMode(OwnershipMode mode) {
        DecorateSettings d = DecorateSettings.DEFAULTS;
        return new DecorateSettings(
                d.maxPlaceDistance(), d.maxItemsPerBlock(), d.maxItemsPerChunk(), d.defaultPlayerLimit(),
                d.rotationStepDegrees(), d.autoCleanupOnSupportBreak(), d.dropSurvivalOnAutoCleanup(),
                d.creativeDropOnPickup(), mode != OwnershipMode.ANYONE, d.renderChunkRadius(),
                d.defaultPlacementMode(), d.requireSneakForPlace(), d.globalPlacementEnabled(),
                d.hoverDisplayNameEnabled(), d.hoverCheckIntervalTicks(), d.hoverDisplayScale(),
                d.hoverVerticalOffset(), mode, ProtectionSettings.DEFAULTS
        );
    }

    @Test
    void enforcesBlockLimitAndProfileBlacklist() {
        profileResolver.registerSource(new ProfileSource() {
            @Override
            public String sourceId() {
                return "test";
            }

            @Override
            public List<ProfileEntry> loadProfiles() {
                return List.of(new ProfileEntry(
                        new ProfileMatcher() {
                            @Override
                            public int priority() {
                                return 100;
                            }

                            @Override
                            public boolean matches(ItemInspection inspection, ItemStack item) {
                                return inspection.material() == Material.BEDROCK;
                            }
                        },
                        new PlacementProfile(
                                "no_bedrock", 100, false,
                                PlacementProfile.DEFAULT.allowedFaces(),
                                PlacementProfile.DEFAULT.displayTransform(),
                                PlacementProfile.DEFAULT.scale(),
                                0.02, 0f, PoseMode.FLAT, 0.35f, 0.35f, null, null
                        )
                ));
            }
        });

        Player player = mockPlayer(UUID.randomUUID(), "Steve", GameMode.CREATIVE);
        service.setPlayerPlacementEnabled(player.getUniqueId(), true);
        var blockedProfile = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), mockItem(Material.BEDROCK, 1));
        assertFalse(blockedProfile.accepted());
        assertEquals(PlacementService.OutcomeReason.PROFILE_NOT_PLACEABLE, blockedProfile.reason());
    }

    @Test
    void enforcesPlayerAndGlobalPlacementTogglesAndSessionReset() {
        UUID playerId = UUID.randomUUID();
        Player player = mockPlayer(playerId, "Steve", GameMode.SURVIVAL);
        ItemStack stack = mockItem(Material.PAPER, 3);

        // Personal placement starts disabled by default while global is enabled
        assertTrue(service.isGlobalEnabled());
        assertFalse(service.isPlayerPlacementEnabled(playerId));
        var defaultDisabled = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertFalse(defaultDisabled.accepted());
        assertEquals(PlacementService.OutcomeReason.PLAYER_DISABLED, defaultDisabled.reason());

        // Toggle ON allows placement
        assertTrue(service.togglePlayerPlacementEnabled(playerId));
        assertTrue(service.isPlayerPlacementEnabled(playerId));
        var placed = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertTrue(placed.accepted());
        UUID itemId = placed.placedItem().id();

        // Personal toggle OFF blocks placement, preserves interaction, and session clear resets to default (false)
        assertFalse(service.togglePlayerPlacementEnabled(playerId));
        assertFalse(service.isPlayerPlacementEnabled(playerId));
        var playerDisabled = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertFalse(playerDisabled.accepted());
        assertEquals(PlacementService.OutcomeReason.PLAYER_DISABLED, playerDisabled.reason());
        assertTrue(service.handleInteraction(player, itemId, DecorInteractEvent.Action.ROTATE).accepted());

        service.setPlayerPlacementEnabled(playerId, true);
        assertTrue(service.isPlayerPlacementEnabled(playerId));
        service.clearPlayerSession(playerId);
        assertFalse(service.isPlayerPlacementEnabled(playerId));

        // Global toggle OFF blocks both placement and interaction even when personal toggle is ON
        service.setPlayerPlacementEnabled(playerId, true);
        assertFalse(service.toggleGlobalEnabled());
        assertFalse(service.isGlobalEnabled());
        var globalDisabledPlace = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stack);
        assertFalse(globalDisabledPlace.accepted());
        assertEquals(PlacementService.OutcomeReason.GLOBAL_DISABLED, globalDisabledPlace.reason());

        var globalDisabledInteract = service.handleInteraction(player, itemId, DecorInteractEvent.Action.PICKUP);
        assertFalse(globalDisabledInteract.accepted());
        assertEquals(PlacementService.OutcomeReason.GLOBAL_DISABLED, globalDisabledInteract.reason());

        // updateSettings re-syncs globalEnabled from config
        service.updateSettings(DecorateSettings.DEFAULTS);
        assertTrue(service.isGlobalEnabled());
        assertTrue(service.handleInteraction(player, itemId, DecorInteractEvent.Action.PICKUP).accepted());
    }

    @Test
    void placesItemsAtActualPartialBlockSurfaceHeightInFreeAndSnapModes() {
        Player player = mockPlayer(UUID.randomUUID(), "Steve", GameMode.SURVIVAL);
        service.setPlayerPlacementEnabled(player.getUniqueId(), true);
        ItemStack stack = mockItem(Material.PAPER, 5);
        double offset = PlacementProfile.DEFAULT.normalOffset();

        // Bottom slab at y = 64.5 (FREE)
        var slabPlace = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.33, 64.5, 20.77), stack);
        assertTrue(slabPlace.accepted());
        assertEquals(64.5 + offset, slabPlace.placedItem().pose().exactPosition().y(), 1e-6);
        assertEquals(new BlockCoordinate("world", 10, 64, 20), slabPlace.placedItem().supportBlock());

        // Pressure plate / carpet at y = 64.0625 (SNAP 1/16)
        service.setPlayerMode(player.getUniqueId(), new dev.decorate.api.model.PlacementMode(
                dev.decorate.api.model.PlacementMode.Mode.SNAP, 16
        ));
        var platePlace = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.30, 64.0625, 20.68), stack);
        assertTrue(platePlace.accepted());
        assertEquals(10.3125, platePlace.placedItem().pose().exactPosition().x(), 1e-6);
        assertEquals(64.0625 + offset, platePlace.placedItem().pose().exactPosition().y(), 1e-6);
        assertEquals(20.6875, platePlace.placedItem().pose().exactPosition().z(), 1e-6);
    }

    @Test
    void placementEligibilityHookReturnsPassThroughAndUpdatePlacedItemSyncsState() {
        Player player = mockPlayer(UUID.randomUUID(), "Alex", GameMode.SURVIVAL);
        service.setPlayerPlacementEnabled(player.getUniqueId(), true);

        ItemStack stationItem = mockItem(Material.BARREL, 1);
        ItemStack bottleItem = mockItem(Material.GLASS_BOTTLE, 2);

        service.registerEligibilityHook((p, block, face, stack) ->
                stack.getType() == Material.BARREL
                        ? dev.decorate.api.spi.PlacementEligibilityHook.Result.PASS_THROUGH
                        : dev.decorate.api.spi.PlacementEligibilityHook.Result.ALLOW);

        var passOutcome = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), stationItem);
        assertFalse(passOutcome.accepted());
        assertEquals(PlacementService.OutcomeReason.PASS_THROUGH, passOutcome.reason());
        assertEquals(1, stationItem.getAmount());

        var placeOutcome = service.tryPlace(player, supportBlock, BlockFace.UP, new Vec3d(10.5, 65.0, 20.5), bottleItem);
        assertTrue(placeOutcome.accepted());
        PlacedItem placed = placeOutcome.placedItem();

        java.util.List<UUID> evictedIds = new java.util.ArrayList<>();
        service.setOnItemUpdated(evictedIds::add);

        PlacedItem updated = placed.withSerializedItem(new byte[] {9, 9, 9}, "brewery:item/wine_in_glass");
        assertTrue(service.updatePlacedItem(updated));
        assertEquals(List.of(placed.id()), evictedIds);
        assertArrayEquals(new byte[] {9, 9, 9}, registry.findById(placed.id()).orElseThrow().serializedItem());
        verify(renderer, times(1)).broadcastUpdate(updated);
    }

    private Player mockPlayer(UUID id, String name, GameMode mode) {
        Player p = mock(Player.class);
        when(p.getUniqueId()).thenReturn(id);
        when(p.getName()).thenReturn(name);
        when(p.getGameMode()).thenReturn(mode);
        when(p.getLocation()).thenReturn(new Location(world, 10, 65, 22, 0f, 0f));
        when(p.getEffectivePermissions()).thenReturn(Set.of());
        return p;
    }

    private static ItemStack mockItem(Material material, int amount) {
        java.util.concurrent.atomic.AtomicInteger amt = new java.util.concurrent.atomic.AtomicInteger(amount);
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(material);
        when(stack.getAmount()).thenAnswer(inv -> amt.get());
        org.mockito.Mockito.doAnswer(inv -> {
            amt.set(inv.getArgument(0));
            return null;
        }).when(stack).setAmount(org.mockito.ArgumentMatchers.anyInt());
        when(stack.clone()).thenAnswer(inv -> {
            ItemStack cloned = mock(ItemStack.class);
            when(cloned.getType()).thenReturn(material);
            when(cloned.getAmount()).thenReturn(amt.get());
            return cloned;
        });
        return stack;
    }
}
