// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/** Mojang entities a plugin makes without adding them to a world. Only loaded in NMS mode. */
final class NmsEntities {
    private NmsEntities() {}

    /** Paper's entity task lists on the shadow server, which plugins read through it (MagicSpells). */
    static void listSchedulers(Object server) throws ReflectiveOperationException {
        net.minecraft.server.MinecraftServer.class
                .getField("entitySchedulerTickList")
                .set(server, VFolia.ENTITY_SCHEDULERS);
    }

    /** A new Mojang entity of a Bukkit entity class at {@code at} ({@code CraftWorld.createEntity}). */
    static Object create(
            VWorld world, org.bukkit.Location at, Class<? extends org.bukkit.entity.Entity> type, boolean randomize) {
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
        net.minecraft.server.level.ServerLevel level = (net.minecraft.server.level.ServerLevel) NmsBridge.level(world);
        var mojang = (net.minecraft.world.entity.EntityType<?>)
                org.bukkit.craftbukkit.entity.CraftEntityType.bukkitToMinecraftHolder(bukkit)
                        .value();
        net.minecraft.world.entity.Entity entity =
                mojang.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (entity == null) {
            throw new IllegalArgumentException("Cannot spawn an entity for " + type.getName());
        }
        entity.snapTo(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        entity.setYHeadRot(at.getYaw());
        if (randomize && entity instanceof net.minecraft.world.entity.Mob mob) {
            mob.finalizeSpawn(
                    level,
                    level.getCurrentDifficultyAt(mob.blockPosition()),
                    net.minecraft.world.entity.EntitySpawnReason.COMMAND,
                    null);
        }
        return entity;
    }
}
