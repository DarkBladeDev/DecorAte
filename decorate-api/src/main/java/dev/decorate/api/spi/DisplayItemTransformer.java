package dev.decorate.api.spi;

import dev.decorate.api.model.PlacedItem;
import org.bukkit.inventory.ItemStack;

/**
 * Transforms a cloned {@link ItemStack} solely before sending packet metadata for a virtual
 * {@code ItemDisplay}, without modifying {@link PlacedItem#serializedItem()} returned on pickup.
 */
@FunctionalInterface
public interface DisplayItemTransformer {

    /**
     * Produces the visual display stack for the given placed item.
     *
     * @param placedItem persisted placed item record
     * @param displayCopy mutable clone of the deserialized item stack
     * @return transformed stack (typically {@code displayCopy})
     */
    ItemStack transform(PlacedItem placedItem, ItemStack displayCopy);
}
