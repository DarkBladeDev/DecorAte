package dev.decorate.core.config;

import dev.decorate.api.spi.ProtectionAction;

import java.util.Objects;

/**
 * Configuration governing area protection providers and default non-member restrictions.
 *
 * @param enabled master toggle for area protection evaluation
 * @param worldGuardEnabled whether WorldGuard hook integration is active
 * @param protectionStonesEnabled whether ProtectionStones hook integration is active
 * @param protectPsStoneBlock whether placing decorations directly onto a ProtectionStones stone block is blocked
 * @param allowNonMemberPlace default permission for non-members placing inside protected areas when no flag overrides
 * @param allowNonMemberPickup default permission for non-members picking up inside protected areas when no flag overrides
 * @param allowNonMemberRotate default permission for non-members rotating inside protected areas when no flag overrides
 * @param allowNonMemberTogglePose default permission for non-members toggling pose inside protected areas when no flag overrides
 */
public record ProtectionSettings(
        boolean enabled,
        boolean worldGuardEnabled,
        boolean protectionStonesEnabled,
        boolean protectPsStoneBlock,
        boolean allowNonMemberPlace,
        boolean allowNonMemberPickup,
        boolean allowNonMemberRotate,
        boolean allowNonMemberTogglePose
) {

    /** Strict production defaults: protection enabled, all non-member actions blocked. */
    public static final ProtectionSettings DEFAULTS = new ProtectionSettings(
            true,
            true,
            true,
            true,
            false,
            false,
            false,
            false
    );

    /**
     * Returns whether the configured server-wide fallback allows a non-member to perform {@code action}
     * inside a protected area when no explicit region flag overrides it.
     *
     * @param action requested action
     * @return true if allowed by default for non-members
     */
    public boolean isNonMemberActionAllowed(ProtectionAction action) {
        Objects.requireNonNull(action, "action must not be null");
        return switch (action) {
            case PLACE -> allowNonMemberPlace;
            case PICKUP -> allowNonMemberPickup;
            case ROTATE -> allowNonMemberRotate;
            case TOGGLE_POSE -> allowNonMemberTogglePose;
        };
    }
}
