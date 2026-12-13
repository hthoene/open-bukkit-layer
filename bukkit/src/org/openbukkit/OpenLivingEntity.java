// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * NMS mode: what a plugin's subclass of {@code CraftLivingEntity} extends instead (through the
 * generated {@code OpenLivingEntity$Open}, {@link Detached#rewrite}), built with Paper's
 * constructor {@code (CraftServer, LivingEntity)}: a plugin's Bukkit view of its own Mojang entity
 * (SimplePets' pets). The Bukkit methods are those of the entity with the handle's UUID; {@code
 * getHandle()} is the handle.
 */
public abstract class OpenLivingEntity extends org.bukkit.craftbukkit.entity.CraftLivingEntity {
    /** Paper's {@code CraftEntity.entity}: the Mojang entity. */
    protected net.minecraft.world.entity.Entity entity;

    /** {@code server}: Paper's {@code CraftServer}, kept by the generated subclass. */
    protected OpenLivingEntity(Object server, net.minecraft.world.entity.LivingEntity handle) {
        super(Detached.world(handle), handle.getUUID());
        this.entity = handle;
    }
}
