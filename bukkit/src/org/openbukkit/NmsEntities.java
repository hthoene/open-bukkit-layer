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

    /** Paper's {@code Entity.bukkitEntity}: the Bukkit object {@code getBukkitEntity()} gives out once made. */
    private static final class Own {
        static final java.lang.reflect.Field FIELD;

        static {
            try {
                FIELD = net.minecraft.world.entity.Entity.class.getField("bukkitEntity");
            } catch (NoSuchFieldException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    /**
     * Paper's {@code getBukkitEntity()} of a Mojang entity a plugin made that is only in a shadow
     * level (CMI's chat bubbles and holograms: text displays it sends as packets): a Bukkit object
     * of its type whose data, and so every display setter, is the entity's own, kept as the
     * entity's Bukkit object. Null for a player (an NPC plugin's own).
     */
    static Object view(net.minecraft.world.entity.Entity e, VWorld world) {
        if (e instanceof net.minecraft.world.entity.player.Player) {
            return null;
        }
        org.bukkit.entity.EntityType type =
                org.bukkit.craftbukkit.entity.CraftEntityType.minecraftToBukkit(e.getType());
        if (!(VEntity.create(world, e.getUUID(), type) instanceof VEntity view)) {
            return null;
        }
        view.shadow = e;
        view.cacheLocation(new org.bukkit.Location(world, e.getX(), e.getY(), e.getZ(), e.getYRot(), e.getXRot()));
        try {
            Own.FIELD.set(e, view);
        } catch (IllegalAccessException x) {
            throw new IllegalStateException(x);
        }
        return view;
    }

    /** The entity is now in Soulshale's world: its view (if any) reads and writes the world's entity. */
    static void adopted(net.minecraft.world.entity.Entity e) {
        try {
            if (Own.FIELD.get(e) instanceof VEntity view && view.shadow == e) {
                view.shadow = null;
            }
        } catch (IllegalAccessException x) {
            throw new IllegalStateException(x);
        }
    }

    /** The saved data of a Mojang entity as SNBT. */
    static String data(Object entity) {
        var e = (net.minecraft.world.entity.Entity) entity;
        var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(
                net.minecraft.util.ProblemReporter.DISCARDING, e.registryAccess());
        e.saveWithoutId(out);
        return out.buildResult().toString();
    }

    /** Loads a Mojang entity from data (SNBT), as vanilla copies an entity. */
    static void load(Object entity, String snbt) {
        var e = (net.minecraft.world.entity.Entity) entity;
        e.load(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING,
                e.registryAccess(),
                org.openbukkit.nms.Values.tag(snbt)));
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
