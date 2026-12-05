// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.nms;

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
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.UnconfiguredPipelineHandler;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/**
 * The channel of one Soulshale connection while a plugin taps the network (PacketEvents and the
 * like): from the handshake on, with Mojang's pipeline (splitter, prepender, encoder, the
 * {@code Connection} as {@code packet_handler}) on its own {@link InlineLoop}. Soulshale's
 * packets pass the plugins' handlers synchronously ({@link #feed}): a serverbound body enters
 * after the splitter and ends in the collector named {@code decoder} (Soulshale has decoded and
 * handles it); a clientbound body enters below the encoder and ends in the collector after the
 * prepender, so it never reaches the head and is not sent twice. What plugins send while a
 * packet is fed (their handlers' answers to it) reaches the head and goes to Soulshale as the
 * player's packet, past the packet listeners. What they send at any other time (from the server
 * thread, a scheduler) Soulshale queues behind the packets queued so far and feeds through the
 * pipeline when it writes it ({@link Deferred}): as on a Netty loop, the handlers see the
 * connection's packets in the order the client gets them.
 */
final class TapChannel extends AbstractChannel {
    private static final ChannelMetadata METADATA = new ChannelMetadata(false);
    static final String DECODER = "decoder";
    static final String COLLECTOR = "soulshale_tap";
    static final String DEFERRED = "soulshale_deferred";
    static final String SENDER = "soulshale_sender";

    final long id;
    final InlineLoop loop = new InlineLoop();
    final TapConnection connection;
    private final ChannelConfig config = new DefaultChannelConfig(this);
    private final SocketAddress remote;
    private final SocketAddress local;
    volatile UUID player;
    /** The connection's state ({@link Taps#HANDSHAKE} ... {@link Taps#PLAY}), as the last packet had it. */
    volatile int state = Taps.HANDSHAKE;
    /** The profile of the login, once the server accepted it. */
    volatile com.mojang.authlib.GameProfile profile;
    /** Paper's connection object while plugins configure the connection ({@link Configuration}). */
    volatile ConfigurationConnection configuration;
    volatile long lastPacket = System.nanoTime();
    /** Held while the state changes and while {@link Taps} asks whether the connection is open. */
    final Object stateLock = new Object();
    /**
     * From the end of the configuration ({@link Configuration#finish}) until a clientbound play
     * packet passes the handlers: a handler may hold the play packets until the player joined
     * (PacketEvents does on Paper) and write them later, outside a fed packet. They wait in
     * {@link #early} and go right before the next clientbound packet, in their place: sent at
     * once they would queue behind Soulshale's packets written since (the client would get the
     * world before its login).
     */
    volatile boolean gate;
    /** Frames written outside a fed packet while {@link #gate} is up (on the loop only). */
    private final ArrayList<byte[]> early = new ArrayList<>();
    /** Closed by Soulshale (the player left, the tap stopped): no kick back. */
    volatile boolean quiet;
    private volatile boolean open = true;
    private Object fed;
    private boolean fedServerbound;
    /** Packets the handlers passed on before the fed serverbound packet itself (a translator's). */
    private boolean extraBefore;
    /**
     * Serverbound packets went to Soulshale's queue (a translator's own tick task, its answers
     * while a clientbound packet passed, a handler's replacement of a fed packet): Soulshale may
     * not have taken them yet, so the next fed packet goes behind them.
     */
    private boolean queued;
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

    /**
     * The connection is in {@code state} now: packets plugins send through Mojang's encoder are
     * encoded for it (configuration or play).
     */
    void enter(int state) {
        if (this.state == state) {
            return;
        }
        this.state = state;
        if (state == Taps.CONFIGURATION || state == Taps.PLAY) {
            loop.call(() -> {
                if (pipeline().get("encoder") != null) {
                    pipeline().replace("encoder", "encoder", state == Taps.PLAY
                            ? new PacketEncoder<>(Nms.clientbound()) : new PacketEncoder<>(ConfigurationProtocols.CLIENTBOUND));
                }
                return null;
            });
        }
    }

    /** The pipeline as Mojang's server builds it, with the collectors in place of the decoding. */
    void configure() {
        ChannelPipeline pipeline = pipeline();
        Connection.configureSerialization(pipeline, PacketFlow.SERVERBOUND, false, null);
        // Soulshale feeds whole frames: no read demand to wait for.
        pipeline.remove(FlowControlHandler.class);
        pipeline.replace(DECODER, DECODER, new Inbound());
        pipeline.addAfter("prepender", COLLECTOR, new Outbound());
        connection.configurePacketHandler(pipeline);
        pipeline.addLast(DEFERRED, new Deferred());
        pipeline.addFirst(SENDER, new Sender());
        // As Paper's channel initializer ends: ViaVersion adds its handlers here.
        ChannelInitializeListenerHolder.callListeners(this);
    }

    /**
     * One of Soulshale's packet bodies through the plugins' handlers, on the calling thread.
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
            if (!serverbound && !early.isEmpty()) {
                sendEarly(around);
            }
            ChannelHandlerContext start = pipeline().context(serverbound ? "splitter" : "encoder");
            if (start == null && !serverbound) {
                start = pipeline().context("outbound_config");
            }
            if (start == null) {
                return null;
            }
            boolean behind = serverbound && queued;
            if (serverbound) {
                queued = false;
            }
            ByteBuf buf = Unpooled.buffer(body.length).writeBytes(body);
            fed = buf;
            fedServerbound = serverbound;
            extraBefore = false;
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
                if (!serverbound) {
                    gate = false;
                }
                if ((extraBefore || behind) && Nms.host().receiveConnection(id, out)) {
                    // Behind the packets that came before it (ViaBackwards ends the client's
                    // previous tick before a movement, or from its tick task).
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

    /** The frames held since the configuration ended, right before the clientbound packet being fed. */
    private void sendEarly(Taps.Around before) {
        UUID p = player;
        EntityIds.check();
        for (byte[] body : early) {
            if (before != null && before.insert(false, body)) {
                continue;
            }
            if (p != null) {
                Nms.host().sendPacket(p, body, true);
            }
        }
        early.clear();
    }

    /**
     * Takes the fed packet when it arrives at a collector; false for any other message. A handler
     * that translates packets (ViaVersion's decoder and encoder) releases the fed buffer and
     * passes a new one on: the first buffer that arrives after that is what became of it.
     */
    private boolean capture(Object msg, boolean serverbound) {
        if (!(msg instanceof ByteBuf buf) || !(fed instanceof ByteBuf original) || captured != null
                || serverbound != fedServerbound
                || (msg != original && original.refCnt() != 0)) {
            return false;
        }
        byte[] out = new byte[buf.readableBytes()];
        buf.getBytes(buf.readerIndex(), out);
        captured = out;
        ReferenceCountUtil.release(buf);
        return true;
    }

    /** Where serverbound packets end: Soulshale decodes and handles them. */
    private final class Inbound extends ChannelDuplexHandler {
        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (!capture(msg, true)) {
                if (msg instanceof ByteBuf buf) {
                    // More than the fed packet (a translator's extra packets, its answers in the
                    // client's place while a clientbound packet passes, a plugin's own): Soulshale
                    // handles them after it.
                    if (buf.isReadable()) {
                        byte[] body = new byte[buf.readableBytes()];
                        buf.getBytes(buf.readerIndex(), body);
                        if (Nms.host().receiveConnection(id, body)) {
                            // Soulshale may not have taken it when the next fed packet comes
                            // back (PacketEvents' replacement of a dropped movement): that one
                            // goes behind it.
                            queued = true;
                            if (fed != null && fedServerbound && captured == null) {
                                extraBefore = true;
                            }
                        }
                    }
                    ReferenceCountUtil.release(msg);
                } else if (msg instanceof Packet<?>) {
                    ReferenceCountUtil.release(msg);
                } else {
                    ctx.fireChannelRead(msg);
                }
            }
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            if (msg instanceof UnconfiguredPipelineHandler.InboundConfigurationTask) {
                // Soulshale keeps the protocol state; there is no Mojang decoder to swap.
                promise.setSuccess();
            } else {
                ctx.write(msg, promise);
            }
        }
    }

    /**
     * Where a packet a plugin writes to the channel starts. Outside a fed packet its body goes
     * to Soulshale with the packet listeners: the tap feeds it through the handlers when the
     * connection writes it, after the packets queued before it. Passing the handlers at once
     * would show it to them before those packets while the client gets it after them (an
     * anti-cheat's transaction would count as sent before a teleport it follows).
     */
    private final class Deferred extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            UUID p = player;
            if (fed == null && p != null && state == Taps.PLAY && msg instanceof ByteBuf buf) {
                byte[] body = new byte[buf.readableBytes()];
                buf.getBytes(buf.readerIndex(), body);
                ReferenceCountUtil.release(buf);
                if (body.length > 0) {
                    EntityIds.check();
                    Nms.host().sendPacket(p, body, false);
                }
                promise.trySuccess();
                return;
            }
            ctx.write(msg, promise);
        }
    }

    /**
     * Next to the head: a frame a plugin sends goes to Soulshale when it is written, not when the
     * channel is flushed (a handler that writes without a flush while a clientbound packet is fed
     * still gets its frame around that packet).
     */
    private final class Sender extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            if (msg instanceof ByteBuf frame) {
                try {
                    if (frame.isReadable()) {
                        send(frame);
                    }
                } finally {
                    ReferenceCountUtil.release(frame);
                }
                promise.trySuccess();
            } else {
                ctx.write(msg, promise);
            }
        }
    }

    /** Where Soulshale's clientbound packets end after the plugins' handlers. */
    private final class Outbound extends ChannelOutboundHandlerAdapter {
        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
            if (capture(msg, false)) {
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
            // Soulshale handles the packets.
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

    /** A frame a plugin sent ({@code VarInt} length, packet id, fields) to Soulshale without its length. */
    private void send(ByteBuf frame) {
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
        UUID p = player;
        if (p == null || state != Taps.PLAY) {
            // Before the player is in play (a translator answering in the server's place, a
            // configuration task): to the connection, after the packet that passes.
            Nms.host().sendConnection(id, body);
            return;
        }
        if (gate && fed == null) {
            early.add(body);
            return;
        }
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
                promise.setFailure(new UnsupportedOperationException("a Soulshale connection is connected already"));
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
     * add their handlers to it, and every new Soulshale connection arrives on it as a child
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
