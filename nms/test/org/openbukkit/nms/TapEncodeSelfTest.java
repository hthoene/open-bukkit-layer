// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import static org.openbukkit.nms.SelfTest.check;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatEnterPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

/**
 * A clientbound packet that a handler sees as an object leaves the tap the same whether the tap encodes
 * it itself or a handler for bytes below the encoder makes it pass Netty's own way: the same body, the
 * same packets around it in the same order, whatever the handler does with it.
 */
final class TapEncodeSelfTest {
    private TapEncodeSelfTest() {}

    /** What the handler does with the packet that passes. */
    private static final int ACTIONS = 9;

    static void run() {
        List<byte[]> bodies = new ArrayList<>();
        for (Packet<?> packet : List.of(
                new ClientboundSystemChatPacket(Component.literal("hello ä"), false),
                new ClientboundSetChunkCacheRadiusPacket(7),
                new ClientboundRemoveEntitiesPacket(1, 200, 70000),
                ClientboundPlayerCombatEnterPacket.INSTANCE,
                new ClientboundSystemChatPacket(Component.literal("x".repeat(3000)), true),
                ClientboundStartConfigurationPacket.INSTANCE)) {
            bodies.add(Nms.encode(packet));
        }
        // The bundle delimiter: Mojang's codec only knows its own instance.
        bodies.add(new byte[] {0});
        Random random = new Random(3005);
        List<int[]> script = new ArrayList<>();
        for (int i = 0; i < 400; i++) {
            script.add(new int[] {random.nextInt(bodies.size()), random.nextInt(ACTIONS)});
        }
        List<String> own = pass(48, bodies, script, false);
        List<String> netty = pass(49, bodies, script, true);
        for (int i = 0; i < script.size(); i++) {
            check(
                    own.get(i).equals(netty.get(i)),
                    "packet " + Arrays.toString(script.get(i)) + " passes alike: " + own.get(i) + " / " + netty.get(i));
        }
        check(own.stream().distinct().count() > ACTIONS, "the handler's changes arrive");
        whileBusy(bodies.get(1));
    }

    /**
     * A packet that passes as the server thread waits for a busy loop before it is the server
     * thread: a handler of the client's packet may wait for that one.
     */
    private static void whileBusy(byte[] body) {
        TapChannel c = TapCloseSelfTest.play(51, UUID.randomUUID());
        var busy = new CountDownLatch(1);
        var free = new CountDownLatch(1);
        Thread handler = Thread.ofPlatform()
                .start(() -> c.loop.call(() -> {
                    busy.countDown();
                    await(free);
                    return null;
                }));
        await(busy);
        check("busy".equals(c.loop.callIfFree(() -> "ran", "busy")), "no wait for a busy loop");
        var passed = CompletableFuture.supplyAsync(() -> c.feedAsServerThread(body, null) == null);
        free.countDown();
        check(passed.join(), "the packet passes unchanged once the loop is free");
        try {
            handler.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<String> pass(long connection, List<byte[]> bodies, List<int[]> script, boolean bytes) {
        UUID player = UUID.randomUUID();
        TapChannel c = TapCloseSelfTest.play(connection, player);
        int[] action = {0};
        c.pipeline().addBefore(TapChannel.PACKET_HANDLER, "selftest-objects", new ChannelDuplexHandler() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
                Packet<?> own = new ClientboundSetChunkCacheRadiusPacket(20 + action[0]);
                switch (action[0]) {
                    case 1 -> ctx.write(own, promise);
                    case 2 -> {
                        ctx.write(own);
                        ctx.write(msg, promise);
                    }
                    case 3 -> {
                        ctx.write(msg, promise);
                        ctx.write(own);
                    }
                    case 4 -> {
                        ctx.write(msg);
                        ctx.write(msg, promise);
                    }
                    case 5 -> promise.setSuccess();
                    case 6 -> {
                        if (msg instanceof ClientboundSetChunkCacheRadiusPacket) {
                            Fields.setInt(msg, ClientboundSetChunkCacheRadiusPacket.class, "radius", 99);
                        } else if (msg instanceof ClientboundRemoveEntitiesPacket) {
                            // Mojang's encoder fails on it: the packet does not go out.
                            Fields.set(msg, ClientboundRemoveEntitiesPacket.class, "entityIds", null);
                        }
                        promise.addListener(f -> {
                            if (!f.isSuccess()) {
                                ctx.write(own);
                            }
                        });
                        ctx.write(msg, promise);
                    }
                    case 7 -> throw new IllegalStateException("the self test's handler fails");
                    default -> ctx.write(msg, promise);
                }
            }
        });
        if (bytes) {
            c.pipeline().addBefore("encoder", "selftest-bytes", new ChannelOutboundHandlerAdapter());
        }
        List<String> seen = new ArrayList<>();
        for (int[] step : script) {
            action[0] = step[1];
            byte[] body = bodies.get(step[0]);
            StringBuilder around = new StringBuilder();
            byte[] out = Taps.packet(Taps.CLIENTBOUND, Taps.PLAY, connection, player, null, body, (after, b) -> {
                around.append(after ? " after " : " before ").append(Arrays.toString(b));
                return true;
            });
            seen.add((out == null ? "kept" : out == Taps.CANCEL ? "dropped" : Arrays.toString(out)) + around);
        }
        Nms.quit(player, null);
        Nms.awaitCloses();
        return seen;
    }
}
