// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * Compatibility name of CraftBukkit's mobs with AI, for plugins that test for it (LagFixer). The
 * layer's mobs are not instances: their handles are no Mojang mobs, so such tests take the
 * plugin's other path.
 */
public abstract class CraftCreature extends CraftLivingEntity {
    protected CraftCreature(VWorld world, UUID uuid) {
        super(world, uuid);
    }
}
