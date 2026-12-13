// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.entity;

import java.util.UUID;
import org.openbukkit.VWorld;

/** CraftBukkit's class of the same name in its place in the entity class hierarchy (see {@link org.openbukkit.CraftEntities}). */
public abstract class CraftSpellcaster extends CraftIllager implements org.bukkit.entity.Spellcaster {
    protected CraftSpellcaster(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    @Override
    public net.minecraft.world.entity.monster.illager.SpellcasterIllager getHandle() {
        org.openbukkit.NmsMode.require("CraftSpellcaster.getHandle");
        return (net.minecraft.world.entity.monster.illager.SpellcasterIllager) org.openbukkit.NmsMode.handle(this);
    }
}
