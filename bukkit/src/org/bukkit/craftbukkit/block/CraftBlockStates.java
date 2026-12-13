// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.block;

import org.bukkit.Material;
import org.bukkit.craftbukkit.util.CraftMagicNumbers;
import org.openbukkit.NmsMode;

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

    /**
     * Paper's detached snapshot (no world) of a Mojang block state at {@code pos}, with
     * {@code tag} (may be null) as its block entity's data where the block has one; the
     * CommandAPI's block state arguments make theirs with it.
     */
    public static org.bukkit.block.BlockState getBlockState(
            net.minecraft.core.RegistryAccess registry,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.nbt.CompoundTag tag) {
        NmsMode.require("CraftBlockStates.getBlockState");
        java.util.Map<String, Object> data =
                tag == null ? java.util.Map.of() : org.openbukkit.Snbt.compound(NmsMode.snbt(tag));
        return org.openbukkit.ArgumentValues.blockState(
                net.minecraft.world.level.block.Block.getId(state), pos.getX(), pos.getY(), pos.getZ(), data);
    }
}
