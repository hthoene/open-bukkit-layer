// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import dev.soulshale.bukkit.VWorld;
import java.util.UUID;

/**
 * Compatibility name of mannequins: plugins test entities against it ({@code instanceof}
 * CraftMannequin, Emotecraft). Soulshale's entities are never of this class.
 */
public abstract class CraftMannequin extends CraftLivingEntity {
    protected CraftMannequin(VWorld world, UUID uuid) {
        super(world, uuid);
    }
}
