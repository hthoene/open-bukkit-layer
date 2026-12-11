// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.Material;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;

/** Compatibility name of CraftBukkit's block state factory (NMS mode): which blocks have a block entity. */
public final class CraftBlockStates {
    private CraftBlockStates() {}

    /**
     * The snapshot class of a material's block: {@link CraftBlockEntityState} for blocks with a
     * block entity (Mojang's {@code EntityBlock}), else {@link CraftBlockState}.
     */
    public static Class<? extends CraftBlockState> getBlockStateType(Material material) {
        return material.isBlock()
                        && CraftMagicNumbers.getBlock(material) instanceof net.minecraft.world.level.block.EntityBlock
                ? CraftBlockEntityState.class
                : CraftBlockState.class;
    }
}
