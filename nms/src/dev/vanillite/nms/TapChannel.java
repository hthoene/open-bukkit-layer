// SPDX-License-Identifier: Apache-2.0
package dev.vanillite.nms;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.AbstractChannel;
import io.netty.channel.AbstractServerChannel;
import io.netty.channel.ChannelConfig;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelMetadata;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultChannelConfig;
import io.netty.channel.EventLoop;
import io.netty.handler.flow.FlowControlHandler;
import io.netty.util.ReferenceCountUtil;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.UnconfiguredPipelineHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * The channel of one Vanillite connection while a plugin taps the network (PacketEvents and the
 * like): from the handshake on, with Mojang's pipeline (splitter, prepender, encoder, the
 * {@code Connection} as {@code packet_handler}) on its own {@link InlineLoop}. Vanillite's
 * packets pass the plugins' handlers synchronously ({@link #feed}): a serverbound body enters
 * after the splitter and ends in the collector named {@code decoder} (Vanillite has decoded and
 * handles it); a clientbound body enters below the encoder and ends in the collector after the
 * prepender, so it never reaches the head and is not sent twice. What else reaches the head
 * (packets plugins send) goes to Vanillite as the player's packet, past the packet listeners.
 */
final class TapChannel extends AbstractChannel {
    private static final ChannelMetadata METADATA = new ChannelMetadata(false);
    static final String DECODER = "decoder";
    static final String COLLECTOR = "vanillite_tap";

    final long id;
    final InlineLoop loop = new InlineLoop();
    final TapConnection connection;
    private final ChannelConfig config = new DefaultChannelConfig(this);
    private final SocketAddress remote;
    private final SocketAddress local;
    volatile UUID player;
    volatile long lastPacket = System.nanoTime();
    /** Closed by Vanillite (the player left, the tap stopped): no kick back. */
    volatile boolean quiet;
    private volatile boolean open = true;
    private Object fed;
    private byte[] captured;
    /** While a clientbound packet is fed: where the frames plugins send meanwhile go. */
    private Taps.Around around;

    TapChannel(Server parent, long id, String address) {
        super(parent);
        this.id = id;
        this.remote = address(address);
        this.local = parent.localAddress0();
        this.connection = new TapConnection(this);
    }

    /** The pipeline as Mojang's server builds it, with the collectors in place of the decoding. */
    void configure() {
        ChannelPipeline pipeline = pipeline();
        Connection.configureSerialization(pipeline, PacketFlow.SERVERBOUND, false, null);
        // Vanillite feeds whole frames: no read demand to wait for.
        pipeline.remove(FlowControlHandler.class);
        pipeline.replace(DECODER, DECODER, new Inbound());
        pipeline.addAfter("prepender", COLLECTOR, new Outbound());
        connection.configurePacketHandler(pipeline);
    }

    /**
     * One of Vanillite's packet bodies through the plugins' handlers, on the calling thread.
     *
     * @return null when they left it as it is, {@link Taps#CANCEL} when they dropped it, else
     *     the body they made of it
     */
    byte[] feed(boolean serverbound, byte[] body, Taps.Around around) {
        return loop.call(() -> {
            lastPacket = System.nanoTime();
            if (!isActive()) {
                return null;
            }
            ChannelHandlerContext start = pipeline().context(serverbound ? "splitter" : "encoder");
            if (start == null && !serverbound) {
                start = pipeline().context("outbound_config");
            }
            if (start == null) {
                return null;
            }
            ByteBuf buf = Unpooled.buffer(body.length).writeBytes(body);
            fed = buf;
            captured = null;
            this.around = around;
            try {
                if (serverbound) {
                    start.fireChannelRead(buf);
                } else {
                    start.write(buf, newPromise());
                }
                byte[] out = captured;
                // A handler that drops a packet may also pass it on emptied (PacketEvents does
                // for serverbound ones); Mojang's decoder skips empty frames, so it is dropped.
                if (out == null || out.length == 0) {
                    return Taps.CANCEL;
                }
                return Arrays.equals(out, body) ? null : out;
            } finally {
                fed = null;
                captured = null;
                this.around = null;
            }
        });
    }

    /** Takes the fed packet when it arrives at a collector; false for any other message. */
    private boolean capture(Object msg) {
        if (msg != fed || !(msg instanceof ByteBuf buf)) {
            return false;
        }
        byte[] out = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), out);
        captured = out;
        ReferenceCountUtil.release(buf);
        return true;
    }

    /** Where serverbound packets end: Vanillite decodes and handles them. */
    private final class Inbound extends ChannelDuplexHandler {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (!capture(msg)) {
                if (msg instanceof ByteBuf || msg instanceof Packet<?>) {
                    ReferenceCountUtil.release(msg);
                } else {
                    ctx.fireChannelRead(msg);
                }
            }
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            if (msg instanceof UnconfiguredPipelineHandler.InboundConfigurationTask) {
                // Vanillite keeps the protocol state; there is no Mojang decoder to swap.
                promise.setSuccess();
            } else {
                ctx.write(msg, promise);
            }
        }
    }

    /** Where Vanillite's clientbound packets end after the plugins' handlers. */
    private final class Outbound extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            if (capture(msg)) {
                promise.trySuccess();
            } else {
                ctx.write(msg, promise);
            }
        }
    }

    /** The connection of a tapped channel; a player mirror takes it over at join. */
    static final class TapConnection extends Connection {
        private final TapChannel channel;

        TapConnection(TapChannel channel) {
            super(PacketFlow.SERVERBOUND);
            this.channel = channel;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, Packet<?> packet) {
            // Vanillite handles the packets.
        }

        @Override
        public void disconnect(DisconnectionDetails details) {
            UUID p = channel.player;
            if (p != null && !channel.quiet) {
                channel.quiet = true;
                Nms.host().kick(p, Values.toJson(details.reason()));
            }
        }
    }

    @Override
    protected void doWrite(ChannelOutboundBuffer in) {
        for (Object msg = in.current(); msg != null; msg = in.current()) {
            if (msg instanceof ByteBuf frame && frame.isReadable()) {
                send(frame);
            }
            in.remove();
        }
    }

    /** A frame a plugin sent ({@code VarInt} length, packet id, fields) to Vanillite without its length. */
    private void send(ByteBuf frame) {
        UUID p = player;
        if (p == null) {
            // Before the login there is no player to send to; Vanillite owns those packets.
            return;
        }
        int i = frame.readerIndex();
        while (i < frame.writerIndex() && (frame.getByte(i) & 0x80) != 0) {
            i++;
        }
        i++;
        if (i >= frame.writerIndex()) {
            return;
        }
        byte[] body = new byte[frame.writerIndex() - i];
        frame.getBytes(i, body);
        EntityIds.check();
        // Sent while a clientbound packet passes (an anti-cheat's transaction around an entity
        // move): right before it if it has not reached the collector yet, else right after.
        Taps.Around a = around;
        if (a != null && a.insert(captured != null, body)) {
            return;
        }
        Nms.host().sendPacket(p, body, true);
    }

    private static SocketAddress address(String text) {
        if (text != null) {
            int colon = text.lastIndexOf(':');
            if (colon > 0) {
                String host = text.substring(0, colon);
                if (host.startsWith("[") && host.endsWith("]")) {
                    host = host.substring(1, host.length() - 1);
                }
                try {
                    return new InetSocketAddress(InetAddress.ofLiteral(host), Integer.parseInt(text.substring(colon + 1)));
                } catch (IllegalArgumentException e) {
                    // a virtual connection's own text
                }
            }
        }
        return new InetSocketAddress(InetAddress.ofLiteral("0.0.0.0"), 0);
    }

    @Override
    protected AbstractUnsafe newUnsafe() {
        return new AbstractUnsafe() {
            @Override
            public void connect(SocketAddress remoteAddress, SocketAddress localAddress, ChannelPromise promise) {
                promise.setFailure(new UnsupportedOperationException("a Vanillite connection is connected already"));
            }
        };
    }

    @Override
    protected boolean isCompatible(EventLoop eventLoop) {
        return eventLoop == loop;
    }

    @Override
    protected SocketAddress localAddress0() {
        return local;
    }

    @Override
    protected SocketAddress remoteAddress0() {
        return remote;
    }

    @Override
    protected void doBind(SocketAddress localAddress) {}

    @Override
    protected void doDisconnect() {
        open = false;
    }

    @Override
    protected void doClose() {
        open = false;
    }

    @Override
    protected void doBeginRead() {}

    @Override
    public ChannelConfig config() {
        return config;
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public boolean isActive() {
        return open && isRegistered();
    }

    @Override
    public ChannelMetadata metadata() {
        return METADATA;
    }

    /**
     * The shadow server's listening channel ({@code ServerConnectionListener.channels}): plugins
     * add their handlers to it, and every new Vanillite connection arrives on it as a child
     * channel ({@code channelRead}), as on a Netty server.
     */
    static final class Server extends AbstractServerChannel {
        final InlineLoop loop = new InlineLoop();
        private final ChannelConfig config = new DefaultChannelConfig(this);
        private final SocketAddress local;
        private volatile boolean open = true;

        Server() {
            this.local = new InetSocketAddress(InetAddress.ofLiteral("0.0.0.0"), 0);
        }

        @Override
        protected boolean isCompatible(EventLoop eventLoop) {
            return eventLoop == loop;
        }

        @Override
        protected SocketAddress localAddress0() {
            return local;
        }

        @Override
        protected void doBind(SocketAddress localAddress) {}

        @Override
        protected void doClose() {
            open = false;
        }

        @Override
        protected void doBeginRead() {}

        @Override
        public ChannelConfig config() {
            return config;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public boolean isActive() {
            return open && isRegistered();
        }
    }
}
