// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import org.bukkit.util.Vector;

/** Compatibility name: Bukkit vectors and Mojang's (NMS mode). */
public final class CraftVector {
    private CraftVector() {}

    public static Vector toBukkit(net.minecraft.world.phys.Vec3 vec) {
        return new Vector(vec.x(), vec.y(), vec.z());
    }

    public static Vector toBukkit(net.minecraft.core.BlockPos pos) {
        return new Vector(pos.getX(), pos.getY(), pos.getZ());
    }

    public static net.minecraft.world.phys.Vec3 toVec3(Vector vec) {
        return new net.minecraft.world.phys.Vec3(vec.getX(), vec.getY(), vec.getZ());
    }

    /** CraftBukkit's older name of {@link #toVec3}. */
    public static net.minecraft.world.phys.Vec3 toNMS(Vector vec) {
        return toVec3(vec);
    }

    public static net.minecraft.core.BlockPos toBlockPos(Vector vec) {
        return net.minecraft.core.BlockPos.containing(vec.getX(), vec.getY(), vec.getZ());
    }
}
