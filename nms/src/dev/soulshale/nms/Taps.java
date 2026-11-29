// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerConnectionListener;

/**
 * The shadow server's network ({@code MinecraftServer.getConnection()}) for plugins that tap
 * Netty (PacketEvents, ProtocolLib-like injectors): a listening channel in {@code channels} and
 * a {@link TapChannel} in {@code connections} for every Vanillite connection, from its handshake
 * on. Vanillite's packet stream is only tapped while some plugin has a handler on the listening
 * channel (checked every second); then every packet of every state passes the connection's
 * pipeline once, synchronously. Without such a handler nothing is subscribed and no channel
 * exists.
 */
public final class Taps {
    private Taps() {}

    /** Directions and states as the plugin ABI numbers them. */
    public static final int CLIENTBOUND = 0, SERVERBOUND = 1;
    public static final int HANDSHAKE = 0, PLAY = 4;
    /** {@link #packet}: the plugins dropped the packet. */
    public static final byte[] CANCEL = new byte[0];

    /**
     * Sends a packet body right before or after the clientbound packet being fed (to its
     * connection only, past the packet listeners); false when it cannot.
     */
    @FunctionalInterface
    public interface Around {
        boolean insert(boolean after, byte[] body);
    }

    private static final String ACCEPTOR = "vanillite_acceptor";
    /** Vanilla drops a connection that sends nothing for 30 s (its read timeout). */
    private static final long IDLE_NANOS = TimeUnit.SECONDS.toNanos(30);

    private static volatile TapChannel.Server server;
    private static volatile List<Connection> connections;
    private static volatile boolean tapping;
    private static final Map<Long, TapChannel> BY_CONNECTION = new ConcurrentHashMap<>();
    private static final Map<UUID, TapChannel> BY_PLAYER = new ConcurrentHashMap<>();

    @ChannelHandler.Sharable
    private static final class Acceptor extends ChannelInboundHandlerAdapter {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            // The child is registered by open(), after the plugins' handlers saw it.
        }
    }

    /** Gives the shadow server its network (at start, before plugins enable). */
    @SuppressWarnings("unchecked")
    static void init(MinecraftServer s) {
        ServerConnectionListener listener = new ServerConnectionListener(s);
        TapChannel.Server channel = new TapChannel.Server();
        channel.loop.register(channel).syncUninterruptibly();
        channel.pipeline().addLast(ACCEPTOR, new Acceptor());
        ChannelFuture future = channel.newSucceededFuture();
        ((List<ChannelFuture>) Fields.get(listener, ServerConnectionListener.class, "channels")).add(future);
        connections = (List<Connection>) Fields.get(listener, ServerConnectionListener.class, "connections");
        Fields.set(s, MinecraftServer.class, "connection", listener);
        server = channel;
        VirtualChannel.loop().scheduleWithFixedDelay(Taps::check, 1, 1, TimeUnit.SECONDS);
    }

    /** Starts or stops tapping as plugins add or remove their handlers; drops idle connections. */
    private static void check() {
        try {
            TapChannel.Server s = server;
            boolean wanted = s.pipeline().names().stream().anyMatch(n -> !n.equals(ACCEPTOR)
                    && !n.startsWith("DefaultChannelPipeline$TailContext"));
            if (wanted != tapping) {
                if (wanted && !Nms.host().packetTap(true)) {
                    return;
                }
                tapping = wanted;
                if (!wanted) {
                    Nms.host().packetTap(false);
                    BY_CONNECTION.values().forEach(Taps::closeQuietly);
                } else {
                    Nms.host().log(NmsHost.INFO, "A plugin taps the network (" + s.pipeline().names()
                            + "): Vanillite's packets pass the Netty pipelines from now on");
                }
            }
            long now = System.nanoTime();
            for (TapChannel c : BY_CONNECTION.values()) {
                if (now - c.lastPacket > IDLE_NANOS && (c.player == null || Nms.host().player(c.player) == null)) {
                    closeQuietly(c);
                }
            }
        } catch (Throwable t) {
            Nms.host().log(NmsHost.ERROR, "Network tap check failed: " + t);
        }
    }

    /**
     * One of Vanillite's packets through its connection's pipeline (on the network thread that
     * writes or reads it).
     *
     * @param player the player, null before the login
     * @param around where packets the plugins send while a clientbound packet passes go (in
     *     order around it, as on a Netty channel), null to send them after it
     * @return null to leave it, {@link #CANCEL} to drop it, else the new body
     */
    public static byte[] packet(int direction, int state, long connection, UUID player, String address, byte[] body,
            Around around) {
        if (!tapping || connection == 0) {
            return null;
        }
        TapChannel c = BY_CONNECTION.get(connection);
        if (c == null) {
            // Connections that started before the tap stay untapped.
            if (state != HANDSHAKE || direction != SERVERBOUND) {
                return null;
            }
            c = open(connection, address);
            if (c == null) {
                return null;
            }
        }
        if (player != null && c.player == null) {
            c.player = player;
            BY_PLAYER.put(player, c);
        }
        return c.feed(direction == SERVERBOUND, body, direction == SERVERBOUND ? null : around);
    }

    private static TapChannel open(long id, String address) {
        TapChannel.Server s = server;
        TapChannel c = new TapChannel(s, id, address);
        c.configure();
        // Plugins' server handlers see the new channel first (and add their initializers).
        s.loop.call(() -> {
            s.pipeline().fireChannelRead(c);
            return null;
        });
        c.loop.call(() -> {
            c.loop.register(c);
            return null;
        });
        if (!c.isActive()) {
            return null;
        }
        // Clientbound packets of plugins are encoded for play (the only state they send in).
        c.loop.call(() -> {
            c.connection.setupOutboundProtocol(Nms.clientbound());
            return null;
        });
        BY_CONNECTION.put(id, c);
        connections.add(c.connection);
        c.closeFuture().addListener(f -> forget(c));
        return c;
    }

    private static void forget(TapChannel c) {
        BY_CONNECTION.remove(c.id, c);
        UUID p = c.player;
        if (p != null) {
            BY_PLAYER.remove(p, c);
        }
        connections.remove(c.connection);
    }

    private static void closeQuietly(TapChannel c) {
        c.quiet = true;
        c.close();
    }

    /** The tapped channel of an online player, null when the player's connection is not tapped. */
    static TapChannel channel(UUID player) {
        return BY_PLAYER.get(player);
    }

    /** A player left: the channel closes (plugins see the disconnect). */
    static void quit(UUID player) {
        TapChannel c = BY_PLAYER.remove(player);
        if (c != null) {
            closeQuietly(c);
        }
    }
}
