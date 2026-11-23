package dev.decorate.api.spi;

import dev.decorate.api.model.PlacedItem;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Protection integration hook evaluated before placement or interaction mutates world state.
 */
public interface ProtectionHook {

    /**
     * Human-readable hook identifier (e.g., {@code WorldGuard}, {@code ProtectionStones}).
     *
     * @return hook name
     */
    String name();

    /**
     * Evaluates whether the player is allowed to place a decoration targeting {@code targetLocation}
     * attached to {@code supportBlock}.
     *
     * @param player placing player
     * @param targetLocation exact placement location
     * @param supportBlock supporting block
     * @return protection evaluation status
     */
    ProtectionStatus evaluatePlace(Player player, Location targetLocation, Block supportBlock);

    /**
     * Evaluates whether the player is allowed to perform the specified action on an existing item.
     *
     * @param player interacting player
     * @param item target placed item
     * @param action requested action
     * @return protection evaluation status
     */
    ProtectionStatus evaluateInteraction(Player player, PlacedItem item, ProtectionAction action);
}
