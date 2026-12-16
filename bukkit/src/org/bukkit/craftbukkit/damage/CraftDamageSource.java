// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.damage;

import java.util.Objects;
import net.kyori.adventure.pointer.Pointers;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;

/**
 * A damage source (built by a plugin or the layer for an event) under CraftBukkit's name: plugins
 * cast {@code event.getDamageSource()} to it and read {@link #getHandle()} (NMS mode).
 */
public class CraftDamageSource implements DamageSource {
    private final DamageType type;
    private final Entity causing;
    private final Entity direct;
    private final Location location;
    private final Pointers context;
    private volatile net.minecraft.world.damagesource.DamageSource handle;

    public CraftDamageSource(DamageType type, Entity causing, Entity direct, Location location, Pointers context) {
        this.type = type;
        this.causing = causing;
        this.direct = direct;
        this.location = location;
        this.context = context;
    }

    /** Mojang's damage source of the same type, entities (their mirrors) and place, built once (NMS mode). */
    public net.minecraft.world.damagesource.DamageSource getHandle() {
        org.openbukkit.NmsMode.require("CraftDamageSource.getHandle");
        var h = handle;
        if (h == null) {
            h = (net.minecraft.world.damagesource.DamageSource) org.openbukkit.NmsMode.damageSource(this);
            handle = h;
        }
        return h;
    }

    @Override
    public DamageType getDamageType() {
        return type;
    }

    @Override
    public Entity getCausingEntity() {
        return causing;
    }

    @Override
    public Entity getDirectEntity() {
        return direct;
    }

    @Override
    public Location getDamageLocation() {
        return location == null ? null : location.clone();
    }

    @Override
    public Location getSourceLocation() {
        return location != null ? location.clone() : direct != null ? direct.getLocation() : null;
    }

    @Override
    public boolean isIndirect() {
        return causing != direct;
    }

    @Override
    public float getFoodExhaustion() {
        return type.getExhaustion();
    }

    @Override
    public boolean scalesWithDifficulty() {
        return switch (type.getDamageScaling()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case WHEN_CAUSED_BY_LIVING_NON_PLAYER ->
                causing instanceof org.bukkit.entity.LivingEntity && !(causing instanceof org.bukkit.entity.Player);
        };
    }

    @Override
    public Pointers getDamageContext() {
        return context;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CraftDamageSource s
                && type.equals(s.type)
                && Objects.equals(causing, s.causing)
                && Objects.equals(direct, s.direct)
                && Objects.equals(location, s.location)
                && Objects.equals(context, s.context);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, causing, direct, location, context);
    }

    @Override
    public String toString() {
        return "CraftDamageSource{type=" + type.getKey() + ", causing=" + causing + ", direct=" + direct + ", location="
                + location + "}";
    }
}
