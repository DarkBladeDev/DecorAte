package dev.decorate.core.config;

/**
 * Policy controlling who may interact with an existing placed item after protection checks pass.
 */
public enum OwnershipMode {
    /** Only the item owner (or {@code decorate.bypass.owner}) may interact. */
    STRICT_OWNER,
    /** Owners or members of an active covering protection may also interact; wilderness remains owner-only. */
    PROTECTION_MEMBERS,
    /** Anyone who passes protection checks may interact, regardless of item ownership. */
    ANYONE
}
