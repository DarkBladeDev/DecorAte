package dev.decorate.hooks.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import dev.decorate.api.model.PlacedItem;
import dev.decorate.api.spi.ProtectionAction;
import dev.decorate.api.spi.ProtectionHook;
import dev.decorate.api.spi.ProtectionStatus;
import dev.decorate.core.config.ProtectionSettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * {@link ProtectionHook} integrating with WorldGuard 7.x regions and custom per-action flags
 * ({@code decorate-place}, {@code decorate-interact}, {@code decorate-pickup},
 * {@code decorate-rotate}, {@code decorate-pose}).
 */
public final class WorldGuardProtectionHook implements ProtectionHook {

    public static final String FLAG_PLACE_NAME = "decorate-place";
    public static final String FLAG_INTERACT_NAME = "decorate-interact";
    public static final String FLAG_PICKUP_NAME = "decorate-pickup";
    public static final String FLAG_ROTATE_NAME = "decorate-rotate";
    public static final String FLAG_POSE_NAME = "decorate-pose";

    private static volatile @Nullable StateFlag placeFlag;
    private static volatile @Nullable StateFlag interactFlag;
    private static volatile @Nullable StateFlag pickupFlag;
    private static volatile @Nullable StateFlag rotateFlag;
    private static volatile @Nullable StateFlag poseFlag;

    private final QueryAdapter queryAdapter;
    private final Function<String, @Nullable World> worldLookup;
    private final Supplier<ProtectionSettings> settingsSupplier;

    public WorldGuardProtectionHook() {
        this(() -> ProtectionSettings.DEFAULTS);
    }

    public WorldGuardProtectionHook(Supplier<ProtectionSettings> settingsSupplier) {
        this(
                new LiveWorldGuardAdapter(),
                name -> Bukkit.getServer() == null ? null : Bukkit.getWorld(name),
                settingsSupplier
        );
    }

    public WorldGuardProtectionHook(
            QueryAdapter queryAdapter,
            Function<String, @Nullable World> worldLookup
    ) {
        this(queryAdapter, worldLookup, () -> ProtectionSettings.DEFAULTS);
    }

    public WorldGuardProtectionHook(
            QueryAdapter queryAdapter,
            Function<String, @Nullable World> worldLookup,
            Supplier<ProtectionSettings> settingsSupplier
    ) {
        this.queryAdapter = Objects.requireNonNull(queryAdapter, "queryAdapter must not be null");
        this.worldLookup = Objects.requireNonNull(worldLookup, "worldLookup must not be null");
        this.settingsSupplier = Objects.requireNonNull(settingsSupplier, "settingsSupplier must not be null");
    }

    /**
     * Registers DecorAte's custom WorldGuard flags during {@code JavaPlugin#onLoad()}.
     * Safe to invoke even if WorldGuard is not installed or flags were already registered.
     *
     * @param logger plugin logger
     */
    public static void registerFlags(Logger logger) {
        try {
            FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
            placeFlag = registerStateFlag(registry, FLAG_PLACE_NAME, false, logger);
            interactFlag = registerStateFlag(registry, FLAG_INTERACT_NAME, false, logger);
            pickupFlag = registerStateFlag(registry, FLAG_PICKUP_NAME, false, logger);
            rotateFlag = registerStateFlag(registry, FLAG_ROTATE_NAME, false, logger);
            poseFlag = registerStateFlag(registry, FLAG_POSE_NAME, false, logger);
        } catch (NoClassDefFoundError | IllegalStateException ex) {
            logger.fine("WorldGuard flag registration skipped: " + ex.getMessage());
        }
    }

    public static @Nullable StateFlag flagFor(ProtectionAction action) {
        return switch (action) {
            case PLACE -> placeFlag;
            case PICKUP -> pickupFlag;
            case ROTATE -> rotateFlag;
            case TOGGLE_POSE -> poseFlag;
        };
    }

    public static @Nullable StateFlag interactFlag() {
        return interactFlag;
    }

    /**
     * Queries the explicit WorldGuard state of a custom DecorAte action flag at {@code location}.
     *
     * @param player acting player
     * @param location target location
     * @param action requested action
     * @return explicit state ({@code ALLOW}, {@code DENY}) or {@code null} when unset or unavailable
     */
    public static @Nullable StateFlag.State queryExplicitActionFlag(
            Player player,
            Location location,
            ProtectionAction action
    ) {
        return LiveWorldGuardAdapter.queryFlag(player, location, flagFor(action));
    }

    /**
     * Queries the explicit WorldGuard state of {@code decorate-interact} at {@code location}.
     *
     * @param player acting player
     * @param location target location
     * @return explicit state ({@code ALLOW}, {@code DENY}) or {@code null} when unset or unavailable
     */
    public static @Nullable StateFlag.State queryExplicitInteractFlag(Player player, Location location) {
        return LiveWorldGuardAdapter.queryFlag(player, location, interactFlag);
    }

    private static @Nullable StateFlag registerStateFlag(
            FlagRegistry registry,
            String name,
            boolean defaultAllow,
            Logger logger
    ) {
        try {
            StateFlag flag = new StateFlag(name, defaultAllow);
            registry.register(flag);
            return flag;
        } catch (FlagConflictException conflict) {
            Flag<?> existing = registry.get(name);
            if (existing instanceof StateFlag existingState) {
                return existingState;
            }
            logger.warning("WorldGuard flag conflict for '" + name + "' with incompatible type; falling back to BUILD.");
            return null;
        }
    }

    @Override
    public String name() {
        return "WorldGuard";
    }

    @Override
    public ProtectionStatus evaluatePlace(Player player, Location targetLocation, Block supportBlock) {
        ProtectionSettings settings = settingsSupplier.get();
        if (!settings.enabled() || !settings.worldGuardEnabled()) {
            return ProtectionStatus.UNPROTECTED;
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
        if (!settings.enabled() || !settings.worldGuardEnabled()) {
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
        boolean hasRegion = queryAdapter.hasApplicableNonGlobalRegion(location);
        boolean isMember = hasRegion && queryAdapter.isRegionMember(player, location);

        if (queryAdapter.hasBypass(player, location)) {
            if (!hasRegion) {
                return ProtectionStatus.UNPROTECTED;
            }
            return isMember ? ProtectionStatus.MEMBER_ALLOWED : ProtectionStatus.FLAG_ALLOWED;
        }

        StateFlag.State specificState = queryAdapter.queryActionFlagState(player, location, action);
        if (specificState == StateFlag.State.DENY) {
            return ProtectionStatus.DENIED;
        }
        if (specificState == StateFlag.State.ALLOW) {
            return isMember ? ProtectionStatus.MEMBER_ALLOWED : ProtectionStatus.FLAG_ALLOWED;
        }

        if (action != ProtectionAction.PLACE) {
            StateFlag.State interactState = queryAdapter.queryInteractFlagState(player, location);
            if (interactState == StateFlag.State.DENY) {
                return ProtectionStatus.DENIED;
            }
            if (interactState == StateFlag.State.ALLOW) {
                return isMember ? ProtectionStatus.MEMBER_ALLOWED : ProtectionStatus.FLAG_ALLOWED;
            }
        }

        boolean canBuild = queryAdapter.testBuild(player, location);
        if (!hasRegion) {
            if (canBuild) {
                return ProtectionStatus.UNPROTECTED;
            }
            return settings.isNonMemberActionAllowed(action)
                    ? ProtectionStatus.FLAG_ALLOWED
                    : ProtectionStatus.DENIED;
        }

        if (isMember && canBuild) {
            return ProtectionStatus.MEMBER_ALLOWED;
        }
        if (canBuild) {
            // Region allows building for non-members (e.g. build=allow or passthrough=allow)
            return ProtectionStatus.FLAG_ALLOWED;
        }
        return settings.isNonMemberActionAllowed(action)
                ? ProtectionStatus.FLAG_ALLOWED
                : ProtectionStatus.DENIED;
    }

    /**
     * Adapter around WorldGuard's static runtime state for unit testability.
     */
    public interface QueryAdapter {
        boolean hasBypass(Player player, Location location);

        @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action);

        @Nullable StateFlag.State queryInteractFlagState(Player player, Location location);

        boolean hasApplicableNonGlobalRegion(Location location);

        boolean testBuild(Player player, Location location);

        boolean isRegionMember(Player player, Location location);
    }

    private static final class LiveWorldGuardAdapter implements QueryAdapter {

        @Override
        public boolean hasBypass(Player player, Location location) {
            if (location.getWorld() == null) {
                return false;
            }
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            return WorldGuard.getInstance().getPlatform().getSessionManager()
                    .hasBypass(localPlayer, BukkitAdapter.adapt(location.getWorld()));
        }

        @Override
        public @Nullable StateFlag.State queryActionFlagState(Player player, Location location, ProtectionAction action) {
            return queryFlag(player, location, flagFor(action));
        }

        @Override
        public @Nullable StateFlag.State queryInteractFlagState(Player player, Location location) {
            return queryFlag(player, location, interactFlag());
        }

        private static @Nullable StateFlag.State queryFlag(Player player, Location location, @Nullable StateFlag flag) {
            if (flag == null) {
                return null;
            }
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            return query.queryState(BukkitAdapter.adapt(location), localPlayer, flag);
        }

        @Override
        public boolean hasApplicableNonGlobalRegion(Location location) {
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            ApplicableRegionSet regions = query.getApplicableRegions(BukkitAdapter.adapt(location));
            for (ProtectedRegion region : regions) {
                if (!ProtectedRegion.GLOBAL_REGION.equalsIgnoreCase(region.getId())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean testBuild(Player player, Location location) {
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            return query.testState(BukkitAdapter.adapt(location), localPlayer, Flags.BUILD);
        }

        @Override
        public boolean isRegionMember(Player player, Location location) {
            LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);
            RegionQuery query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
            ApplicableRegionSet regions = query.getApplicableRegions(BukkitAdapter.adapt(location));
            for (ProtectedRegion region : regions) {
                if (ProtectedRegion.GLOBAL_REGION.equalsIgnoreCase(region.getId())) {
                    continue;
                }
                if (region.isOwner(localPlayer) || region.isMember(localPlayer)) {
                    return true;
                }
            }
            return false;
        }
    }
}
