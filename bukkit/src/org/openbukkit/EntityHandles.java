// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.openbukkit.nms.Nms;
import org.openbukkit.nms.NmsHost;

/**
 * NMS mode: the Mojang entity of a Bukkit entity object ({@code CraftEntity.getHandle()}), and
 * plugins' own Bukkit objects of Mojang entities ({@link OpenEntity}, {@link OpenLivingEntity},
 * {@link OpenMob}): the object a plugin's entity class gives as {@code getBukkitEntity()} is that
 * entity's object everywhere in the layer (as on Paper, where events and lookups hand out {@code
 * getBukkitEntity()}) until the entity is removed.
 */
final class EntityHandles {
    private EntityHandles() {}

    /** The Mojang entity of a Bukkit entity object: its own handle, a player's or the entity's mirror. */
    static Object of(VEntity entity) {
        Object shadow = entity.shadow;
        if (shadow != null) {
            return shadow;
        }
        var draft = VWorldGaps.Unspawned.state(entity);
        if (draft != null) {
            return NmsEntities.draft(entity, draft);
        }
        if (entity instanceof DetachedHuman d) {
            return d.entity;
        }
        if (entity instanceof DetachedPlayer d) {
            return d.entity;
        }
        if (entity instanceof OpenEntity o) {
            return o.entity;
        }
        if (entity instanceof OpenLivingEntity o) {
            return o.entity;
        }
        if (entity instanceof OpenMob o) {
            return o.entity;
        }
        if (entity instanceof VPlayer p) {
            net.minecraft.server.level.ServerPlayer mirror = Nms.player(p.getUniqueId());
            if (mirror == null) {
                // After quit (as on Paper): the last mirror, for plugin tasks that still run.
                if (p.nmsHandle != null) {
                    return p.nmsHandle;
                }
                throw new IllegalStateException("CraftPlayer.getHandle: " + p.getName() + " is offline");
            }
            p.nmsHandle = mirror;
            return mirror;
        }
        Location at = entity.getLocation();
        net.minecraft.world.entity.Entity mirror = Nms.entity(new NmsHost.Entity(
                entity.getUniqueId(),
                entity.getType().getKey().toString(),
                entity.getEntityId(),
                ((VWorld) at.getWorld()).dimensionKey(),
                at.getX(),
                at.getY(),
                at.getZ(),
                at.getYaw(),
                at.getPitch()));
        if (mirror == null) {
            throw new UnsupportedOperationException("CraftEntity.getHandle: no Mojang class for " + entity.getType());
        }
        return mirror;
    }

    private static boolean opened(Object e) {
        return e instanceof OpenEntity || e instanceof OpenLivingEntity || e instanceof OpenMob;
    }

    /** A plugin's Mojang entity became the mirror of a new entity of Soulshale's world ({@link NmsHost#adopted}). */
    static void adopted(net.minecraft.world.entity.Entity e) {
        NmsEntities.adopted(e);
        if (e.getClass().getClassLoader() == net.minecraft.world.entity.Entity.class.getClassLoader()) {
            return; // Mojang's own class: the layer's object
        }
        Object own;
        try {
            // Paper's member, added to Mojang's Entity at load time: the call reaches the plugin's override.
            own = net.minecraft.world.entity.Entity.class
                    .getMethod("getBukkitEntity")
                    .invoke(e);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError x) {
            return;
        }
        // A view the plugin made before the entity had its UUID names another entity: not handed out.
        if (opened(own) && ((Entity) own).getUniqueId().equals(e.getUUID())) {
            Npcs.register((Entity) own);
        }
    }

    /** The entity was removed: its plugin object is no longer handed out. */
    static void forget(UUID uuid) {
        Entity own = Npcs.facade(uuid);
        if (opened(own)) {
            Npcs.unregister(own);
        }
    }
}
