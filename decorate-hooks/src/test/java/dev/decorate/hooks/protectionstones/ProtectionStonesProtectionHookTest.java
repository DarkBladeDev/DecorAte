package dev.decorate.hooks.protectionstones;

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
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProtectionStonesProtectionHookTest {

    @Test
    void enforcesClaimMembershipBorderValidationAndStoneBlockProtection() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");

        UUID memberId = UUID.randomUUID();
        UUID visitorId = UUID.randomUUID();
        Player member = mock(Player.class);
        when(member.getUniqueId()).thenReturn(memberId);
        Player visitor = mock(Player.class);
        when(visitor.getUniqueId()).thenReturn(visitorId);

        Location claimLoc = new Location(world, 20, 64, 20);
        Location outsideLoc = new Location(world, 19.98, 64.5, 20.5);
        Block claimBlock = mock(Block.class);
        when(claimBlock.getLocation()).thenReturn(claimLoc);

        StubStoneAdapter adapter = new StubStoneAdapter();
        adapter.claims.add(key(claimLoc));
        adapter.members.put(key(claimLoc), new HashSet<>(Set.of(memberId)));

        AtomicReference<ProtectionSettings> settings = new AtomicReference<>(ProtectionSettings.DEFAULTS);
        ProtectionStonesProtectionHook hook = new ProtectionStonesProtectionHook(adapter, name -> world, settings::get);
        assertEquals("ProtectionStones", hook.name());

        // Non-member blocked on border (supportBlock inside claim, targetLoc outside)
        assertEquals(ProtectionStatus.DENIED, hook.evaluatePlace(visitor, outsideLoc, claimBlock));

        // Member allowed on claim
        assertEquals(ProtectionStatus.MEMBER_ALLOWED, hook.evaluatePlace(member, outsideLoc, claimBlock));

        // Physical protection stone block is blocked even for claim members by default
        adapter.stoneBlocks.add(claimBlock);
        assertEquals(ProtectionStatus.DENIED, hook.evaluatePlace(member, claimLoc, claimBlock));

        // Allowing placement on stone block via config permits member again
        settings.set(new ProtectionSettings(true, true, true, false, false, false, false, false));
        assertEquals(ProtectionStatus.MEMBER_ALLOWED, hook.evaluatePlace(member, claimLoc, claimBlock));

        // Wilderness (no claim covering support or target) returns UNPROTECTED
        adapter.claims.clear();
        assertEquals(ProtectionStatus.UNPROTECTED, hook.evaluatePlace(visitor, outsideLoc, claimBlock));
    }

    @Test
    void appliesExplicitFlagOverridesAndNonMemberConfigOnClaimInteractions() {
        World world = mock(World.class);
        when(world.getName()).thenReturn("world");

        UUID visitorId = UUID.randomUUID();
        Player visitor = mock(Player.class);
        when(visitor.getUniqueId()).thenReturn(visitorId);

        Location itemLoc = new Location(world, 20.5, 65.02, 20.5);
        PlacedItem item = sampleItem(itemLoc);

        StubStoneAdapter adapter = new StubStoneAdapter();
        adapter.claims.add(key(itemLoc));

        AtomicReference<ProtectionSettings> settings = new AtomicReference<>(ProtectionSettings.DEFAULTS);
        ProtectionStonesProtectionHook hook = new ProtectionStonesProtectionHook(adapter, name -> world, settings::get);

        // Non-member blocked by default for all interaction actions
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.ROTATE));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.TOGGLE_POSE));

        // Explicit flag allow for ROTATE enables only ROTATE for non-members
        adapter.actionFlags.put(ProtectionAction.ROTATE, StateFlag.State.ALLOW);
        assertEquals(ProtectionStatus.FLAG_ALLOWED, hook.evaluateInteraction(visitor, item, ProtectionAction.ROTATE));
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));

        // Global config allows TOGGLE_POSE when flag is unset
        settings.set(new ProtectionSettings(true, true, true, true, false, false, false, true));
        assertEquals(ProtectionStatus.FLAG_ALLOWED, hook.evaluateInteraction(visitor, item, ProtectionAction.TOGGLE_POSE));

        // Explicit DENY flag overrides global config
        adapter.actionFlags.put(ProtectionAction.TOGGLE_POSE, StateFlag.State.DENY);
        assertEquals(ProtectionStatus.DENIED, hook.evaluateInteraction(visitor, item, ProtectionAction.TOGGLE_POSE));

        // Disabling protectionstones provider returns UNPROTECTED
        settings.set(new ProtectionSettings(true, true, false, true, false, false, false, false));
        assertEquals(ProtectionStatus.UNPROTECTED, hook.evaluateInteraction(visitor, item, ProtectionAction.PICKUP));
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

    private static final class StubStoneAdapter implements ProtectionStonesProtectionHook.StoneRegionAdapter {
        final Set<Block> stoneBlocks = new HashSet<>();
        final Set<String> claims = new HashSet<>();
        final Map<String, Set<UUID>> members = new HashMap<>();
        final Map<ProtectionAction, StateFlag.State> actionFlags = new HashMap<>();
        @Nullable StateFlag.State interactFlag = null;

        @Override
        public boolean isProtectBlock(Block block) {
            return stoneBlocks.contains(block);
        }

        @Override
        public boolean hasClaimAt(Location location) {
            return claims.contains(key(location));
        }

        @Override
        public boolean isClaimMember(Player player, Location location) {
            return members.getOrDefault(key(location), Set.of()).contains(player.getUniqueId());
        }

        @Override
        public @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action) {
            return actionFlags.get(action);
        }

        @Override
        public @Nullable StateFlag.State queryInteractFlagState(Player player, Location location) {
            return interactFlag;
        }
    }
}
