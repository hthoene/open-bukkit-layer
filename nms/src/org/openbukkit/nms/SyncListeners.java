// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import io.netty.buffer.Unpooled;
import java.util.concurrent.atomic.AtomicReferenceArray;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;

/**
 * Clientbound packets a plugin listens to on the server thread (ProtocolLib's listeners without
 * {@code ListenerOptions.ASYNC}). Paper sends nearly all packets on the server thread, so those
 * listeners run while the packet is sent. On another thread ProtocolLib withholds the packet and
 * sends it again from a task, behind everything sent meanwhile: a new world's chunks reached the
 * client before its respawn. So such a packet passes the handlers as the server thread ({@link
 * NmsHost#asServerThread}), which is taken before the connection's loop: what the server thread
 * sends takes them in the same order.
 */
public final class SyncListeners {
    private SyncListeners() {}

    /** Answers on any thread whether a listener takes this packet class on the server thread. */
    public interface Listened {
        boolean by(boolean play, Class<?> packet);
    }

    private static final int IDS = 256;
    private static volatile Listened listened;
    /** Mojang's packet classes by id, as met so far. */
    private static final AtomicReferenceArray<Class<?>> PLAY = new AtomicReferenceArray<>(IDS);

    private static final AtomicReferenceArray<Class<?>> CONFIGURATION = new AtomicReferenceArray<>(IDS);

    /** Who answers from now on; null for nobody. */
    public static void set(Listened now) {
        listened = now;
    }

    /** Whether the clientbound {@code body} passes the handlers as the server thread. */
    static boolean wants(int state, byte[] body) {
        Listened by = listened;
        if (by == null || state != Taps.PLAY && state != Taps.CONFIGURATION) {
            return false;
        }
        Class<?> packet = type(state == Taps.PLAY, body);
        return packet != null && by.by(state == Taps.PLAY, packet);
    }

    private static Class<?> type(boolean play, byte[] body) {
        int id = Taps.packetId(body);
        if (id < 0 || id >= IDS) {
            return null;
        }
        AtomicReferenceArray<Class<?>> types = play ? PLAY : CONFIGURATION;
        Class<?> type = types.get(id);
        if (type == null) {
            ProtocolInfo<?> info = play ? Nms.clientbound() : ConfigurationProtocols.CLIENTBOUND;
            if (info == null) {
                return null;
            }
            try {
                type = info.codec().decode(Unpooled.wrappedBuffer(body)).getClass();
            } catch (RuntimeException e) {
                // The handlers get what the codec cannot read as bytes, no packet.
                return null;
            }
            types.set(id, type);
        }
        return type;
    }
}
