// SPDX-License-Identifier: GPL-3.0-only
package net.minecraft.world.entity;

/**
 * An empty class of this name, only for Citizens' version probe ({@code NMS.loadBridge} looks it
 * up before it loads the bridge of its version, which this adapter replaces). It is found only
 * without NMS mode; with it, Mojang's class comes first. Contains nothing of Mojang's code.
 */
public final class Entity {
    private Entity() {}
}
