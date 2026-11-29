// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.player;

import java.util.Objects;

/** The key of a player property, with whether it may be changed or removed. */
public class PropertyKey {
    /** The player's socket address. */
    public static final PropertyKey SOCKET_ADDRESS = new PropertyKey("socket_address", false, false);
    /** Whether the player's skin was uploaded. */
    public static final PropertyKey SKIN_UPLOADED = new PropertyKey("skin_uploaded", false, false);

    private final String key;
    private final boolean changeable;
    private final boolean removable;

    public PropertyKey(String key, boolean changeable, boolean removable) {
        this.key = key;
        this.changeable = changeable;
        this.removable = removable;
    }

    /** Whether a property stored under {@code other} (a key or its name) may be replaced by this key. */
    public Result isAddAllowed(Object other) {
        if (other instanceof PropertyKey k) {
            if (!key.equals(k.key)) {
                return Result.NOT_EQUALS;
            }
            if (changeable != k.changeable || removable != k.removable) {
                return Result.INVALID_TAGS;
            }
            return changeable ? Result.ALLOWED : Result.NOT_ALLOWED;
        }
        if (other instanceof String s) {
            return key.equals(s) ? (changeable ? Result.ALLOWED : Result.NOT_ALLOWED) : Result.NOT_EQUALS;
        }
        return Result.NOT_EQUALS;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof PropertyKey k && key.equals(k.key));
    }

    @Override
    public int hashCode() {
        return Objects.hash(key);
    }

    public String getKey() {
        return key;
    }

    public boolean isChangeable() {
        return changeable;
    }

    public boolean isRemovable() {
        return removable;
    }

    /** See {@link #isAddAllowed(Object)}. */
    public enum Result {
        NOT_EQUALS,
        INVALID_TAGS,
        NOT_ALLOWED,
        ALLOWED
    }
}
