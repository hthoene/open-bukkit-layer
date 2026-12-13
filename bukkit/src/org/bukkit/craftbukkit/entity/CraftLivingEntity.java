// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/**
 * Compatibility name of living entities (players): {@code getHandle()} (in
 * {@link CraftLivingEntityHandle}) as a {@code LivingEntity}.
 */
public abstract class CraftLivingEntity extends CraftLivingEntityHandle implements org.bukkit.entity.LivingEntity {
    protected CraftLivingEntity(VWorld world, UUID uuid) {
        super(world, uuid);
    }
}
