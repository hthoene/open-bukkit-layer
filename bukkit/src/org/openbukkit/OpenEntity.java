// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * NMS mode: what a plugin's subclass of {@code CraftEntity} extends instead (through the generated
 * {@code OpenEntity$Open}, {@link Detached#rewrite}), built with Paper's constructor {@code
 * (CraftServer, Entity)}: a plugin's Bukkit view of a Mojang entity, e.g. BigDoors' falling block of
 * a moving door or a view of an entity that exists already. The Bukkit methods are those of the
 * entity with the handle's UUID; {@code getHandle()} is the handle.
 */
public abstract class OpenEntity extends VEntity {
    /** Paper's {@code CraftEntity.entity}: the Mojang entity. */
    protected net.minecraft.world.entity.Entity entity;

    /** {@code server}: Paper's {@code CraftServer}, kept by the generated subclass. */
    protected OpenEntity(Object server, net.minecraft.world.entity.Entity handle) {
        super(Detached.world(handle), handle.getUUID());
        this.entity = handle;
    }
}
