// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.util;

/** How a Bedrock player plays, in the order of the client's CurrentInputMode numbers. */
public enum InputMode {
    UNKNOWN,
    KEYBOARD_MOUSE,
    TOUCH,
    CONTROLLER,
    VR;

    private static final InputMode[] VALUES = values();

    public static InputMode fromId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : UNKNOWN;
    }
}
