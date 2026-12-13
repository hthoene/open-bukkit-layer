// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.damage;

import net.kyori.adventure.pointer.Pointers;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of a damage source in NMS mode: the layer's damage sources (of events and
 * built by plugins) are of this class there, and plugins cast to it for Mojang's source
 * ({@link #getHandle}, VillagersRemember). Without NMS mode they are of a class that names no
 * Mojang type, so reflection over a source's methods works without Mojang's classes.
 */
public final class CraftDamageSource implements DamageSource {
    private final DamageSource source;
    private volatile net.minecraft.world.damagesource.DamageSource handle;

    /** The NMS-mode form of {@code source}, which keeps its values. */
    public CraftDamageSource(DamageSource source) {
        this.source = source;
    }

    /**
     * Mojang's damage source of the same type, entities (their mirrors) and position, built once:
     * with a causing or direct entity it has those (its position is the direct entity's), else
     * the damage location when there is one.
     */
    @SuppressWarnings("unchecked")
    public net.minecraft.world.damagesource.DamageSource getHandle() {
        NmsMode.require("CraftDamageSource.getHandle");
        var h = handle;
        if (h == null) {
            var key = org.bukkit.Registry.DAMAGE_TYPE.getKey(source.getDamageType());
            var type = key == null
                    ? null
                    : (net.minecraft.core.Holder<net.minecraft.world.damagesource.DamageType>)
                            NmsMode.registryHolder("damage_type", key);
            if (type == null) {
                throw new IllegalStateException("CraftDamageSource.getHandle: no damage type " + key);
            }
            Entity causing = source.getCausingEntity();
            Entity direct = source.getDirectEntity();
            Location at = source.getDamageLocation();
            if (causing != null || direct != null) {
                h = new net.minecraft.world.damagesource.DamageSource(type, mojang(direct), mojang(causing));
            } else if (at != null) {
                h = new net.minecraft.world.damagesource.DamageSource(
                        type, new net.minecraft.world.phys.Vec3(at.getX(), at.getY(), at.getZ()));
            } else {
                h = new net.minecraft.world.damagesource.DamageSource(type);
            }
            handle = h;
        }
        return h;
    }

    private static net.minecraft.world.entity.Entity mojang(Entity entity) {
        return entity == null ? null : (net.minecraft.world.entity.Entity) NmsMode.handle(entity);
    }

    @Override
    public DamageType getDamageType() {
        return source.getDamageType();
    }

    @Override
    public Entity getCausingEntity() {
        return source.getCausingEntity();
    }

    @Override
    public Entity getDirectEntity() {
        return source.getDirectEntity();
    }

    @Override
    public Location getDamageLocation() {
        return source.getDamageLocation();
    }

    @Override
    public Location getSourceLocation() {
        return source.getSourceLocation();
    }

    @Override
    public boolean isIndirect() {
        return source.isIndirect();
    }

    @Override
    public float getFoodExhaustion() {
        return source.getFoodExhaustion();
    }

    @Override
    public boolean scalesWithDifficulty() {
        return source.scalesWithDifficulty();
    }

    @Override
    public Pointers getDamageContext() {
        return source.getDamageContext();
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CraftDamageSource c && source.equals(c.source);
    }

    @Override
    public int hashCode() {
        return source.hashCode();
    }

    @Override
    public String toString() {
        return "CraftDamageSource" + source;
    }
}
