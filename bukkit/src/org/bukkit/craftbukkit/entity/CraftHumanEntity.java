// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.VWorld;
import java.util.UUID;
import org.bukkit.permissions.PermissibleBase;

/**
 * Compatibility name for players: permission plugins (LuckPerms and others) replace the
 * {@code perm} field by reflection with their own {@link PermissibleBase}; every permission check
 * of the player goes through it. {@code getHandle()} is in {@link CraftHumanEntityHandle}.
 */
public abstract class CraftHumanEntity extends CraftHumanEntityHandle {
    protected PermissibleBase perm;

    protected CraftHumanEntity(VWorld world, UUID uuid) {
        super(world, uuid);
    }
}
