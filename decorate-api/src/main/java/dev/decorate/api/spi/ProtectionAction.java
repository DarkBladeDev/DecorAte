package dev.decorate.api.spi;

import dev.decorate.api.event.DecorInteractEvent;

import java.util.Objects;

/**
 * Granular action evaluated against area protection providers.
 */
public enum ProtectionAction {
    PLACE,
    PICKUP,
    ROTATE,
    TOGGLE_POSE;

    /**
     * Maps an item interaction action to its corresponding {@link ProtectionAction}.
     *
     * @param action interaction action
     * @return protection action
     */
    public static ProtectionAction fromInteractAction(DecorInteractEvent.Action action) {
        Objects.requireNonNull(action, "action must not be null");
        return switch (action) {
            case PICKUP -> PICKUP;
            case ROTATE -> ROTATE;
            case TOGGLE_POSE -> TOGGLE_POSE;
        };
    }
}
