// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import net.minecraft.world.level.Level;

/**
 * What the members Paper adds to Mojang's classes call ({@code dev.vanillite.nms.boot.MojangLoader}
 * generates them): {@code Entity.getBukkitEntity()}, {@code Level.getWorld()},
 * {@code Level.getCraftServer()}, {@code MinecraftServer.getServer()}.
 */
public final class PaperBridge {
    private PaperBridge() {}

    public static Object bukkitEntity(Object entity) {
        return Nms.host().bukkitEntity(entity);
    }

    public static Object bukkitWorld(Object level) {
        return Nms.host().bukkitWorld(((Level) level).dimension().identifier().toString());
    }

    public static Object bukkitServer(Object level) {
        return Nms.host().bukkitServer();
    }

    public static Object server() {
        return Nms.server();
    }
}
