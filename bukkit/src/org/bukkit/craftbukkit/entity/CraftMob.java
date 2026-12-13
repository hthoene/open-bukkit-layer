// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/**
 * Compatibility name of CraftBukkit's mobs, for plugins that test for it (eco) and its subclass
 * {@link CraftCreature}. The layer's mobs are not instances: their handles are no Mojang mobs, so
 * such tests take the plugin's other path.
 */
public abstract class CraftMob extends CraftLivingEntity {
    protected CraftMob(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.Mob getHandle() {
        return (net.minecraft.world.entity.Mob) super.getHandle();
    }
}
