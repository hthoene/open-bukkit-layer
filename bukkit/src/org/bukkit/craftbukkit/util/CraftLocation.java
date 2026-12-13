// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.util;

import org.bukkit.Location;
import org.bukkit.World;

/** Compatibility name: Bukkit locations and Mojang's positions (NMS mode). */
public final class CraftLocation {
    private CraftLocation() {}

    public static Location toBukkit(net.minecraft.world.phys.Vec3 vec, World world) {
        return new Location(world, vec.x(), vec.y(), vec.z());
    }

    public static Location toBukkit(net.minecraft.world.phys.Vec3 vec, World world, float yaw, float pitch) {
        return new Location(world, vec.x(), vec.y(), vec.z(), yaw, pitch);
    }

    public static Location toBukkit(net.minecraft.world.phys.Vec3 vec) {
        return toBukkit(vec, null);
    }

    public static Location toBukkit(net.minecraft.core.Vec3i pos) {
        return toBukkit(pos, (World) null);
    }

    public static Location toBukkit(net.minecraft.core.Vec3i pos, World world) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ());
    }

    public static Location toBukkit(net.minecraft.core.Vec3i pos, World world, float yaw, float pitch) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ(), yaw, pitch);
    }

    public static Location toBukkit(net.minecraft.core.BlockPos pos) {
        return toBukkit(pos, (World) null);
    }

    public static Location toBukkit(net.minecraft.core.BlockPos pos, World world) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ());
    }

    public static Location toBukkit(net.minecraft.core.BlockPos pos, World world, float yaw, float pitch) {
        return new Location(world, pos.getX(), pos.getY(), pos.getZ(), yaw, pitch);
    }

    public static net.minecraft.core.BlockPos toBlockPosition(Location location) {
        return new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    /** The block position of a location (the newer name of {@link #toBlockPosition}). */
    public static net.minecraft.core.BlockPos toBlockPos(Location location) {
        return toBlockPosition(location);
    }

    public static net.minecraft.world.phys.Vec3 toVec3(Location location) {
        return new net.minecraft.world.phys.Vec3(location.getX(), location.getY(), location.getZ());
    }
}
