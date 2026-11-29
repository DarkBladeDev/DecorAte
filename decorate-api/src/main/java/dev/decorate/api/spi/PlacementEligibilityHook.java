package dev.decorate.api.spi;

import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Evaluates whether DecorAte should attempt decorative surface placement for an item or yield
 * ({@link Result#PASS_THROUGH}) so external plugins or vanilla handlers can act uncancelled.
 */
@FunctionalInterface
public interface PlacementEligibilityHook {

    /**
     * Eligibility verdict for a placement trigger.
     */
    enum Result {
        ALLOW,
        PASS_THROUGH
    }

    /**
     * Evaluates whether DecorAte may handle decorative placement for {@code itemStack}.
     *
     * @param player placing player
     * @param supportBlock targeted block
     * @param face targeted block face
     * @param itemStack held item stack
     * @return {@link Result#PASS_THROUGH} to ignore silently, or {@link Result#ALLOW} to proceed
     */
    Result evaluate(Player player, Block supportBlock, BlockFace face, ItemStack itemStack);
}
