package dev.decorate.hooks.worldguard;

import com.sk89q.worldguard.protection.flags.StateFlag;
import dev.decorate.api.model.BlockCoordinate;
import dev.decorate.api.model.DisplayTransformType;
import dev.decorate.api.model.PlacedItem;
import dev.decorate.api.model.PoseMode;
import dev.decorate.api.model.SurfaceFace;
import dev.decorate.api.model.SurfacePose;
import dev.decorate.api.model.Vec3d;
import dev.decorate.api.model.Vec3f;
import dev.decorate.api.spi.ProtectionAction;
import dev.decorate.api.spi.ProtectionStatus;
import dev.decorate.core.config.ProtectionSettings;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorldGuardProtectionHookTest {

    @Test
    void enforcesMembershipByDefaultAndChecksBothBorderLocationsOnPlace() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Player player = mock(Player.class);

        Location supportLoc = new Location(world, 10, 64, 10);
        Location targetLoc = new Location(world, 9.98, 64.5, 10.5);
        Block supportBlock = mock(Block.class);
        when(supportBlock.getLocation()).thenReturn(supportLoc);

        StubQueryAdapter adapter = new StubQueryAdapter();
        // Support block is inside protected region; targetLoc is outside (wilderness)
        adapter.nonGlobalAt.put(key(supportLoc), true);
        adapter.canBuildAt.put(key(supportLoc), false);
        adapter.nonGlobalAt.put(key(targetLoc), false);
        adapter.canBuildAt.put(key(targetLoc), true);

        WorldGuardProtectionHook hook = new WorldGuardProtectionHook(adapter, name -> world);
        assertEquals("WorldGuard", hook.name());

        // Border placement must be denied because supportBlock is protected
        assertEquals(ProtectionStatus.DENIED, hook.evaluatePlace(player, targetLoc, supportBlock));

        // Member inside region gets MEMBER_ALLOWED
        adapter.memberAt.put(key(supportLoc), true);
        adapter.canBuildAt.put(key(supportLoc), true);
        assertEquals(ProtectionStatus.MEMBER_ALLOWED, hook.evaluatePlace(player, targetLoc, supportBlock));

        // Wilderness returns UNPROTECTED
        adapter.nonGlobalAt.put(key(supportLoc), false);
        adapter.memberAt.put(key(supportLoc), false);
        assertEquals(ProtectionStatus.UNPROTECTED, hook.evaluatePlace(player, targetLoc, supportBlock));
    }

    @Test
    void appliesFlagPrecedenceAndNonMemberConfigFallback() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");
        Player visitor = mock(Player.class);

        Location itemLoc = new Location(world, 1.5, 65.02, 1.5);
        PlacedItem item = sampleItem(itemLoc);

        StubQueryAdapter adapter = new StubQueryAdapter();
        adapter.nonGlobalAt.put(key(itemLoc), true);
        adapter.canBuildAt.put(key(itemLoc), false); // non-member cannot build

        AtomicReference<ProtectionSettings> settings = new AtomicReference<>(ProtectionSettings.DEFAULTS);
        WorldGuardProtectionHook hook = new WorldGuardProtectionHook(adapter, name -> world, settings::get);

        // No flags set -> visitor is DENIED for all interactions (even if WG interact flag were allow)
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.ROTATE));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.TOGGLE_POSE));

        // Global config allows ROTATE for non-members when no flag denies it
        settings.set(new ProtectionSettings(true, true, true, true, false, false, true, false));
        assertEquals(ProtectionStatus.FLAG_ALLOWED, hook.evaluateInteraction(visitor, item, ProtectionAction.ROTATE));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));

        // Explicit flag override: decorate-interact=ALLOW enables ROTATE and TOGGLE_POSE,
        // while specific decorate-pickup=DENY overrides both decorate-interact and non-member config
        adapter.interactFlagState = StateFlag.State.ALLOW;
        adapter.actionFlags.put(ProtectionAction.PICKUP, StateFlag.State.DENY);
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));
        assertEquals(ProtectionStatus.FLAG_ALLOWED, hook.evaluateInteraction(visitor, item, ProtectionAction.TOGGLE_POSE));
        assertEquals(ProtectionStatus.FLAG_ALLOWED, hook.evaluateInteraction(visitor, item, ProtectionAction.ROTATE));

        // Even a region member is denied if specific action flag is explicitly DENY
        adapter.memberAt.put(key(itemLoc), true);
        adapter.canBuildAt.put(key(itemLoc), true);
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));

        // Turning off worldGuard provider disables the hook cleanly
        settings.set(new ProtectionSettings(true, false, true, true, false, false, false, false));
        assertEquals(ProtectionStatus.UNPROTECTED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));
    }

    @Test
    void registerFlagsDoesNotThrowWithoutRunningWorldGuardRuntime() {
        assertDoesNotThrow(() -> WorldGuardProtectionHook.registerFlags(Logger.getLogger("Test")));
    }

    private static PlacedItem sampleItem(Location loc) {
        return new PlacedItem(
                UUID.randomUUID(),
                "world",
                new BlockCoordinate("world", loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()),
                new SurfacePose(
                        new Vec3d(loc.getX(), loc.getY(), loc.getZ()),
                        SurfaceFace.UP,
                        0f,
                        PoseMode.FLAT,
                        Vec3f.ONE,
                        DisplayTransformType.FIXED,
                        0.35f,
                        0.35f
                ),
                UUID.randomUUID(),
                "Steve",
                false,
                new byte[] {1},
                "default",
                "decor:mug",
                10L
        );
    }

    private static String key(Location loc) {
        return loc.getX() + "," + loc.getY() + "," + loc.getZ();
    }

    private static final class StubQueryAdapter implements WorldGuardProtectionHook.QueryAdapter {
        final Map<String, Boolean> nonGlobalAt = new HashMap<>();
        final Map<String, Boolean> canBuildAt = new HashMap<>();
        final Map<String, Boolean> memberAt = new HashMap<>();
        final Map<ProtectionAction, StateFlag.State> actionFlags = new HashMap<>();
        @Nullable StateFlag.State interactFlagState = null;
        boolean bypass = false;

        @Override
        public boolean hasBypass(Player player, Location location) {
            return bypass;
        }

        @Override
        public @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action) {
            return actionFlags.get(action);
        }

        @Override
        public @Nullable StateFlag.State queryInteractFlagState(Player player, Location location) {
            return interactFlagState;
        }

        @Override
        public boolean hasApplicableNonGlobalRegion(Location location) {
            return nonGlobalAt.getOrDefault(key(location), false);
        }

        @Override
        public boolean testBuild(Player player, Location location) {
            return canBuildAt.getOrDefault(key(location), true);
        }

        @Override
        public boolean isRegionMember(Player player, Location location) {
            return memberAt.getOrDefault(key(location), false);
        }
    }
}
