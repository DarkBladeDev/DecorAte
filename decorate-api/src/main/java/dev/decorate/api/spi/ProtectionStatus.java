package dev.decorate.api.spi;

import java.util.Objects;

/**
 * Result of evaluating an area protection provider for a player and action.
 */
public enum ProtectionStatus {
    /** No active protection managed by this provider covers the target area. */
    UNPROTECTED,
    /** An active protection covers the area and the player belongs to it (owner/member). */
    MEMBER_ALLOWED,
    /** An active protection covers the area and allows the action via explicit flag or server policy. */
    FLAG_ALLOWED,
    /** An active protection covers the area and denies the action for this player. */
    DENIED;

    /**
     * Combines two protection evaluation statuses using strict precedence:
     * {@code DENIED > MEMBER_ALLOWED > FLAG_ALLOWED > UNPROTECTED}.
     *
     * @param first first status
     * @param second second status
     * @return combined status
     */
    public static ProtectionStatus combine(ProtectionStatus first, ProtectionStatus second) {
        Objects.requireNonNull(first, "first must not be null");
        Objects.requireNonNull(second, "second must not be null");
        if (first == DENIED || second == DENIED) {
            return DENIED;
        }
        if (first == MEMBER_ALLOWED || second == MEMBER_ALLOWED) {
            return MEMBER_ALLOWED;
        }
        if (first == FLAG_ALLOWED || second == FLAG_ALLOWED) {
            return FLAG_ALLOWED;
        }
        return UNPROTECTED;
    }
}
