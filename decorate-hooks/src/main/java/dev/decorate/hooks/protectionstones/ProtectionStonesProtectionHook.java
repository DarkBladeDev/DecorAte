package dev.decorate.hooks.protectionstones;

import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import dev.decorate.api.model.PlacedItem;
import dev.decorate.api.spi.ProtectionAction;
import dev.decorate.api.spi.ProtectionHook;
import dev.decorate.api.spi.ProtectionStatus;
import dev.decorate.core.config.ProtectionSettings;
import dev.decorate.hooks.worldguard.WorldGuardProtectionHook;
import dev.espi.protectionstones.PSRegion;
import dev.espi.protectionstones.ProtectionStones;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * {@link ProtectionHook} integrating with ProtectionStones claims ({@link PSRegion}),
 * stone-block placement protection, claim membership, and underlying WorldGuard flags.
 */
public final class ProtectionStonesProtectionHook implements ProtectionHook {

    private final StoneRegionAdapter adapter;
    private final Function<String, @Nullable World> worldLookup;
    private final Supplier<ProtectionSettings> settingsSupplier;

    public ProtectionStonesProtectionHook() {
        this(() -> ProtectionSettings.DEFAULTS);
    }

    public ProtectionStonesProtectionHook(Supplier<ProtectionSettings> settingsSupplier) {
        this(
                new LiveStoneRegionAdapter(),
                name -> Bukkit.getServer() == null ? null : Bukkit.getWorld(name),
                settingsSupplier
        );
    }

    public ProtectionStonesProtectionHook(
            StoneRegionAdapter adapter,
            Function<String, @Nullable World> worldLookup,
            Supplier<ProtectionSettings> settingsSupplier
    ) {
        this.adapter = Objects.requireNonNull(adapter, "adapter must not be null");
        this.worldLookup = Objects.requireNonNull(worldLookup, "worldLookup must not be null");
        this.settingsSupplier = Objects.requireNonNull(settingsSupplier, "settingsSupplier must not be null");
    }

    @Override
    public String name() {
        return "ProtectionStones";
    }

    @Override
    public ProtectionStatus evaluatePlace(Player player, Location targetLocation, Block supportBlock) {
        ProtectionSettings settings = settingsSupplier.get();
        if (!settings.enabled() || !settings.protectionStonesEnabled()) {
            return ProtectionStatus.UNPROTECTED;
        }
        if (settings.protectPsStoneBlock() && supportBlock != null && adapter.isProtectBlock(supportBlock)) {
            return ProtectionStatus.DENIED;
        }
        ProtectionStatus targetStatus = evaluateAtLocation(player, targetLocation, ProtectionAction.PLACE, settings);
        if (targetStatus == ProtectionStatus.DENIED || supportBlock == null) {
            return targetStatus;
        }
        ProtectionStatus supportStatus = evaluateAtLocation(
                player,
                supportBlock.getLocation(),
                ProtectionAction.PLACE,
                settings
        );
        return ProtectionStatus.combine(targetStatus, supportStatus);
    }

    @Override
    public ProtectionStatus evaluateInteraction(Player player, PlacedItem item, ProtectionAction action) {
        ProtectionSettings settings = settingsSupplier.get();
        if (!settings.enabled() || !settings.protectionStonesEnabled()) {
            return ProtectionStatus.UNPROTECTED;
        }
        World world = worldLookup.apply(item.world());
        if (world == null) {
            return ProtectionStatus.UNPROTECTED;
        }
        Location loc = new Location(
                world,
                item.pose().exactPosition().x(),
                item.pose().exactPosition().y(),
                item.pose().exactPosition().z()
        );
        return evaluateAtLocation(player, loc, action, settings);
    }

    private ProtectionStatus evaluateAtLocation(
            Player player,
            Location location,
            ProtectionAction action,
            ProtectionSettings settings
    ) {
        if (!adapter.hasClaimAt(location)) {
            return ProtectionStatus.UNPROTECTED;
        }
        boolean isMember = adapter.isClaimMember(player, location);

        StateFlag.State specificState = adapter.queryActionFlagState(player, location, action);
        if (specificState == StateFlag.State.DENY) {
            return ProtectionStatus.DENIED;
        }
        if (specificState == StateFlag.State.ALLOW) {
            return isMember ? ProtectionStatus.MEMBER_ALLOWED : ProtectionStatus.FLAG_ALLOWED;
        }

        if (action != ProtectionAction.PLACE) {
            StateFlag.State interactState = adapter.queryInteractFlagState(player, location);
            if (interactState == StateFlag.State.DENY) {
                return ProtectionStatus.DENIED;
            }
            if (interactState == StateFlag.State.ALLOW) {
                return isMember ? ProtectionStatus.MEMBER_ALLOWED : ProtectionStatus.FLAG_ALLOWED;
            }
        }

        if (isMember) {
            return ProtectionStatus.MEMBER_ALLOWED;
        }
        return settings.isNonMemberActionAllowed(action)
                ? ProtectionStatus.FLAG_ALLOWED
                : ProtectionStatus.DENIED;
    }

    /**
     * Adapter around ProtectionStones static lookups for unit testability.
     */
    public interface StoneRegionAdapter {
        boolean isProtectBlock(Block block);

        boolean hasClaimAt(Location location);

        boolean isClaimMember(Player player, Location location);

        @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action);

        @Nullable StateFlag.State queryInteractFlagState(Player player, Location location);
    }

    private static final class LiveStoneRegionAdapter implements StoneRegionAdapter {

        @Override
        public boolean isProtectBlock(Block block) {
            return ProtectionStones.isProtectBlock(block);
        }

        @Override
        public boolean hasClaimAt(Location location) {
            return resolveRegion(location) != null;
        }

        @Override
        public boolean isClaimMember(Player player, Location location) {
            PSRegion region = resolveRegion(location);
            if (region == null) {
                return false;
            }
            UUID playerId = player.getUniqueId();
            if (region.isOwner(playerId) || region.isMember(playerId)) {
                return true;
            }
            try {
                ProtectedRegion wgRegion = region.getWGRegion();
                if (wgRegion != null) {
                    LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
                    return wgRegion.isOwner(localPlayer) || wgRegion.isMember(localPlayer);
                }
            } catch (NoClassDefFoundError | IllegalStateException ignored) {
                // WorldGuard runtime unavailable
            }
            return false;
        }

        @Override
        public @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action) {
            try {
                return WorldGuardProtectionHook.queryExplicitActionFlag(player, location, action);
            } catch (NoClassDefFoundError | IllegalStateException ex) {
                return null;
            }
        }

        @Override
        public @Nullable StateFlag.State queryInteractFlagState(Player player, Location location) {
            try {
                return WorldGuardProtectionHook.queryExplicitInteractFlag(player, location);
            } catch (NoClassDefFoundError | IllegalStateException ex) {
                return null;
            }
        }

        private static @Nullable PSRegion resolveRegion(Location location) {
            PSRegion region = PSRegion.fromLocationGroup(location);
            return region != null ? region : PSRegion.fromLocation(location);
        }
    }
}
