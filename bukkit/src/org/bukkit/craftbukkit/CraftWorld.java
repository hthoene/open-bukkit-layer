// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit;

import org.bukkit.World;
import org.openbukkit.NmsMode;

/** Compatibility name of worlds: {@link #getHandle()} is the world's shadow {@code ServerLevel} (NMS mode). */
public abstract class CraftWorld implements World {
    protected CraftWorld() {}

    /** Declared again by the world's class (Orebfuscator looks it up there only, not in superclasses). */
    @org.openbukkit.Impl.Mirrored
    public net.minecraft.server.level.ServerLevel getHandle() {
        NmsMode.require("CraftWorld.getHandle");
        return (net.minecraft.server.level.ServerLevel) NmsMode.level(this);
    }

    /**
     * A new Mojang entity of a Bukkit entity class at {@code location}, not added to the world
     * (plugins send it to players as a packet-only entity); {@code randomizeData}: a mob gets its
     * spawn data as Vanilla gives it (NMS mode).
     */
    public net.minecraft.world.entity.Entity createEntity(
            org.bukkit.Location location, Class<? extends org.bukkit.entity.Entity> type, boolean randomizeData) {
        NmsMode.require("CraftWorld.createEntity");
        org.bukkit.entity.EntityType bukkit = null;
        for (org.bukkit.entity.EntityType t : org.bukkit.entity.EntityType.values()) {
            if (t.getEntityClass() == type && t != org.bukkit.entity.EntityType.UNKNOWN) {
                bukkit = t;
                break;
            }
        }
        if (bukkit == null || !bukkit.isSpawnable()) {
            throw new IllegalArgumentException("Cannot spawn an entity for " + type.getName());
        }
        net.minecraft.server.level.ServerLevel level = getHandle();
        var mojang = (net.minecraft.world.entity.EntityType<?>)
                org.bukkit.craftbukkit.entity.CraftEntityType.bukkitToMinecraftHolder(bukkit)
                        .value();
        net.minecraft.world.entity.Entity entity =
                mojang.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (entity == null) {
            throw new IllegalArgumentException("Cannot spawn an entity for " + type.getName());
        }
        entity.snapTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        entity.setYHeadRot(location.getYaw());
        if (randomizeData && entity instanceof net.minecraft.world.entity.Mob mob) {
            mob.finalizeSpawn(
                    level,
                    level.getCurrentDifficultyAt(mob.blockPosition()),
                    net.minecraft.world.entity.EntitySpawnReason.COMMAND,
                    null);
        }
        return entity;
    }

    /** Mojang's entities of the world: the mirror of each of its entities (NMS mode). */
    public Iterable<net.minecraft.world.entity.Entity> getNMSEntities() {
        NmsMode.require("CraftWorld.getNMSEntities");
        return getEntities().stream()
                .map(e -> (net.minecraft.world.entity.Entity) NmsMode.handle(e))
                .toList();
    }
}
