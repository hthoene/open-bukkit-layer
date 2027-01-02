// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.configuration.ConfigurationPacketTypes;
import net.minecraft.network.protocol.cookie.CookiePacketTypes;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.handshake.HandshakePacketTypes;
import net.minecraft.network.protocol.login.LoginPacketTypes;
import net.minecraft.network.protocol.ping.PingPacketTypes;
import net.minecraft.network.protocol.status.StatusPacketTypes;
import org.openbukkit.nms.Nms;

/** Mojang's play packets as wire bytes and back ({@link NmsMode#wire}, {@link NmsMode#packet}). */
final class NmsPackets {
    private NmsPackets() {}

    static NmsMode.WirePacket wire(Object packet) {
        if (!(packet instanceof net.minecraft.network.protocol.Packet<?> p)) {
            return null;
        }
        byte[] body = Nms.encode(p);
        return body == null
                ? null
                : new NmsMode.WirePacket(
                        p.type().id().getPath(),
                        p.type().flow() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND,
                        body);
    }

    /** The packet types Mojang declares, with the packet class each one's type argument names. */
    static List<MojangValues.PacketClass> classes() {
        List<MojangValues.PacketClass> out = new ArrayList<>();
        add(out, "game", GamePacketTypes.class);
        add(out, "", CommonPacketTypes.class);
        add(out, "", CookiePacketTypes.class);
        add(out, "", PingPacketTypes.class);
        add(out, "configuration", ConfigurationPacketTypes.class);
        add(out, "login", LoginPacketTypes.class);
        add(out, "status", StatusPacketTypes.class);
        add(out, "handshake", HandshakePacketTypes.class);
        return out;
    }

    private static void add(List<MojangValues.PacketClass> out, String protocol, Class<?> types) {
        for (Field field : types.getFields()) {
            if (field.getType() != PacketType.class || !(field.getGenericType() instanceof ParameterizedType generic)) {
                continue;
            }
            try {
                PacketType<?> type = (PacketType<?>) field.get(null);
                Class<?> packet = generic.getActualTypeArguments()[0] instanceof ParameterizedType p
                        ? (Class<?>) p.getRawType()
                        : (Class<?>) generic.getActualTypeArguments()[0];
                out.add(new MojangValues.PacketClass(
                        protocol,
                        type.flow() == PacketFlow.CLIENTBOUND,
                        type.id().getPath(),
                        packet));
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static Object packet(boolean clientbound, byte[] body) {
        return Nms.decode(clientbound, body);
    }
}
