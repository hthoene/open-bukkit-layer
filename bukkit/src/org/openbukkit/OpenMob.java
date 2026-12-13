// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * NMS mode: what a plugin's subclass of {@code CraftMob} extends instead (through the generated
 * {@code OpenMob$Open}, {@link Detached#rewrite}), built with Paper's constructor {@code
 * (CraftServer, Mob)}: a plugin's Bukkit view of its own Mojang mob (MyPet's pets). The Bukkit
 * methods are those of the entity with the handle's UUID; {@code getHandle()} is the handle.
 */
public abstract class OpenMob extends org.bukkit.craftbukkit.entity.CraftMob {
    /** Paper's {@code CraftEntity.entity}: the Mojang mob. */
    protected net.minecraft.world.entity.Entity entity;

    /** {@code server}: Paper's {@code CraftServer}, kept by the generated subclass. */
    protected OpenMob(Object server, net.minecraft.world.entity.Mob handle) {
        super(Detached.world(handle), handle.getUUID());
        this.entity = handle;
    }
}
