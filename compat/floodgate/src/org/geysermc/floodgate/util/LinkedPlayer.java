// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.util;

import java.util.UUID;

/** The Java account a Bedrock account is linked to. */
public final class LinkedPlayer implements Cloneable {
    private final String javaUsername;
    private final UUID javaUniqueId;
    private final UUID bedrockId;
    private final boolean fromDifferentPlatform;

    private LinkedPlayer(String javaUsername, UUID javaUniqueId, UUID bedrockId, boolean fromDifferentPlatform) {
        this.javaUsername = javaUsername;
        this.javaUniqueId = javaUniqueId;
        this.bedrockId = bedrockId;
        this.fromDifferentPlatform = fromDifferentPlatform;
    }

    public static LinkedPlayer of(String javaUsername, UUID javaUniqueId, UUID bedrockId) {
        return new LinkedPlayer(javaUsername, javaUniqueId, bedrockId, false);
    }

    /** Reads {@link #toString()}'s form ({@code name;javaUuid;bedrockUuid}); null when malformed. */
    public static LinkedPlayer fromString(String text) {
        String[] parts = text == null ? new String[0] : text.split(";");
        if (parts.length != 3) {
            return null;
        }
        try {
            return new LinkedPlayer(parts[0], UUID.fromString(parts[1]), UUID.fromString(parts[2]), true);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public String toString() {
        return javaUsername + ';' + javaUniqueId + ';' + bedrockId;
    }

    @Override
    public LinkedPlayer clone() throws CloneNotSupportedException {
        return (LinkedPlayer) super.clone();
    }

    public String getJavaUsername() {
        return javaUsername;
    }

    public UUID getJavaUniqueId() {
        return javaUniqueId;
    }

    public UUID getBedrockId() {
        return bedrockId;
    }

    public boolean isFromDifferentPlatform() {
        return fromDifferentPlatform;
    }
}
