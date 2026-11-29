// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.util;

/** The platform of a Bedrock client, in the order of the client's DeviceOS numbers. */
public enum DeviceOs {
    UNKNOWN("Unknown"),
    GOOGLE("Android"),
    IOS("iOS"),
    OSX("macOS"),
    AMAZON("Amazon"),
    GEARVR("Gear VR"),
    HOLOLENS("Hololens"),
    UWP("Windows"),
    WIN32("Windows x86"),
    DEDICATED("Dedicated"),
    TVOS("Apple TV"),
    PS4("PlayStation"),
    NX("Switch"),
    XBOX("Xbox"),
    WINDOWS_PHONE("Windows Phone");

    private static final DeviceOs[] VALUES = values();
    private final String displayName;

    DeviceOs(String displayName) {
        this.displayName = displayName;
    }

    /** The platform of a DeviceOS number; {@link #UNKNOWN} for one this list does not know. */
    public static DeviceOs fromId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : UNKNOWN;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
