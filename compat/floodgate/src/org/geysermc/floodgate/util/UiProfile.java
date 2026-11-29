// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.util;

/** The interface layout of a Bedrock client, in the order of the client's UIProfile numbers. */
public enum UiProfile {
    CLASSIC,
    POCKET;

    private static final UiProfile[] VALUES = values();

    public static UiProfile fromId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : CLASSIC;
    }
}
