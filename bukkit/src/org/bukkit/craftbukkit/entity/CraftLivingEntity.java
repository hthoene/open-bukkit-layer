// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * Compatibility name of living entities (players): {@code getHandle()} (in
 * {@link CraftLivingEntityHandle}) as a {@code LivingEntity}.
 */
public abstract class CraftLivingEntity extends CraftLivingEntityHandle {
    protected CraftLivingEntity(VWorld world, UUID uuid) {
        super(world, uuid);
    }
}
