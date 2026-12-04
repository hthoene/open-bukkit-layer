// SPDX-License-Identifier: Apache-2.0
package dev.soulshale.nms;

import io.netty.buffer.ByteBuf;
import io.netty.channel.AbstractChannel;
import io.netty.channel.ChannelConfig;
import io.netty.channel.ChannelMetadata;
import io.netty.channel.ChannelOutboundBuffer;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultChannelConfig;
import io.netty.channel.DefaultEventLoop;
import io.netty.channel.EventLoop;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.UUID;

/**
 * The channel of a player mirror's {@code Connection}: Mojang's own pipeline (frame encoder,
 * packet encoder, bundle unpacker, the connection as {@code packet_handler}) runs on it, so a
 * packet a plugin sends is encoded exactly as by a Vanilla server, and plugins may add their
 * handlers as on Paper. What reaches the head of the pipeline goes to Soulshale as the
 * player's packet. All mirror channels share one event loop thread (started with the first).
 */
final class VirtualChannel extends AbstractChannel {
    private static final ChannelMetadata METADATA = new ChannelMetadata(false);
    private static volatile DefaultEventLoop loop;

    private final ChannelConfig config = new DefaultChannelConfig(this);
    private final UUID player;
    private final SocketAddress remote;
    private volatile boolean open = true;

    VirtualChannel(UUID player, String address) {
        super(null);
        this.player = player;
        this.remote = InetSocketAddress.createUnresolved(address == null ? "0.0.0.0" : address, 0);
    }

    /** Ends the shared event loop, if it runs. */
    static synchronized void shutdown() {
        if (loop != null) {
            loop.shutdownGracefully(0, 1, java.util.concurrent.TimeUnit.SECONDS);
            loop = null;
        }
    }

    /** The shared event loop. */
    static EventLoop loop() {
        DefaultEventLoop l = loop;
        if (l == null) {
            synchronized (VirtualChannel.class) {
                if (loop == null) {
                    loop = new DefaultEventLoop(r -> {
                        Thread t = new Thread(r, "Soulshale NMS network");
                        t.setDaemon(true);
                        return t;
                    });
                }
                l = loop;
            }
        }
        return l;
    }

    @Override
    protected AbstractUnsafe newUnsafe() {
        return new AbstractUnsafe() {
            @Override
            public void connect(SocketAddress remoteAddress, SocketAddress localAddress, ChannelPromise promise) {
                promise.setFailure(new UnsupportedOperationException("a player mirror's channel is connected already"));
            }
        };
    }

    @Override
    protected boolean isCompatible(EventLoop eventLoop) {
        return eventLoop instanceof DefaultEventLoop;
    }

    @Override
    protected SocketAddress localAddress0() {
        return null;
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
    protected void doWrite(ChannelOutboundBuffer in) {
        for (Object msg = in.current(); msg != null; msg = in.current()) {
            if (msg instanceof ByteBuf frame) {
                send(frame);
            }
            in.remove();
        }
    }

    /** A frame ({@code VarInt} length, packet id, fields) to Soulshale without its length. */
    private void send(ByteBuf frame) {
        int i = frame.readerIndex();
        while ((frame.getByte(i) & 0x80) != 0) {
            i++;
        }
        i++;
        byte[] body = new byte[frame.writerIndex() - i];
        frame.getBytes(i, body);
        EntityIds.check();
        Nms.host().sendPacket(player, body);
    }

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
}
