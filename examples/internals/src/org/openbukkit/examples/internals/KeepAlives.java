// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.examples.internals;

import com.mojang.authlib.GameProfile;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ClientDebugInfo;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;

/**
 * The connection of an NPC with a latency of its own, as NpcPlugin builds it: Paper's {@code
 * KeepAlive} looked up by name, the cookie of seven components with it, a game listener on a
 * connection of its own and the latency the tab list packet shows for the NPC.
 */
final class KeepAlives {
    private KeepAlives() {}

    static void run(Logger log, ServerLevel level) throws ReflectiveOperationException {
        Object keepAlive = Class.forName("io.papermc.paper.util.KeepAlive")
                .getConstructor()
                .newInstance();
        MinecraftServer server = ((CraftServer) (Object) Bukkit.getServer()).getServer();
        GameProfile profile = new GameProfile(new UUID(0L, 0x4b41L), "npc_latency");
        ServerPlayer npc = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        CommonListenerCookie cookie = CommonListenerCookie.class
                .getConstructor(
                        GameProfile.class,
                        int.class,
                        ClientInformation.class,
                        boolean.class,
                        ClientDebugInfo.class,
                        Set.class,
                        keepAlive.getClass())
                .newInstance(
                        profile,
                        37,
                        ClientInformation.createDefault(),
                        true,
                        null,
                        new HashSet<>(Set.of("a:b")),
                        keepAlive);
        Object channels = CommonListenerCookie.class.getMethod("channels").invoke(cookie);
        Object kept = CommonListenerCookie.class.getMethod("keepAlive").invoke(cookie);
        log.info("keepalive cookie: latency " + cookie.latency() + ", transferred " + cookie.transferred()
                + ", channels " + channels + ", same keep-alive " + (kept == keepAlive));
        var listener = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), npc, cookie);
        var packet = new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY), List.of(npc));
        log.info(
                "keepalive listener: latency " + listener.latency() + ", npc connection " + (npc.connection == listener)
                        + ", tab latency " + packet.entries().getFirst().latency());
        CommonListenerCookie initial = CommonListenerCookie.createInitial(profile, false);
        Object initialChannels =
                CommonListenerCookie.class.getMethod("channels").invoke(initial);
        Object initialKeepAlive =
                CommonListenerCookie.class.getMethod("keepAlive").invoke(initial);
        log.info("keepalive initial: latency " + initial.latency() + ", channels " + initialChannels + ", keep-alive "
                + (initialKeepAlive != null));
    }
}
