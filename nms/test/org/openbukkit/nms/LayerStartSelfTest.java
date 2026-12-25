// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;

/** The layer's classes before and once NMS mode runs, as plugins meet them while the server starts (#2356). */
final class LayerStartSelfTest {
    private LayerStartSelfTest() {}

    /** The commands plugins added to Mojang's tree. */
    private static final List<Object> COMMANDS = new CopyOnWriteArrayList<>();

    /** The part of the test's host that takes them. */
    interface CommandHost extends NmsHost {
        @Override
        default void registerCommand(Object node) {
            COMMANDS.add(node);
        }
    }

    static void run() throws Exception {
        upstreamCommands();
        Class<?> mode = Class.forName("org.openbukkit.NmsMode");
        var attached = mode.getDeclaredField("attached");
        var running = mode.getDeclaredField("running");
        attached.setAccessible(true);
        running.setAccessible(true);
        attached.set(null, true);
        try {
            Object values = Class.forName("org.openbukkit.VPersistentData")
                    .getConstructor()
                    .newInstance();
            SelfTest.check(
                    values != null,
                    "persistent data (an item's meta) in onLoad, before NMS mode runs (EasyArmorStands)");
            packetHandles();
            running.set(null, true);
            Class<?> type = Class.forName("io.papermc.paper.command.brigadier.PaperCommands");
            Object commands = type.getField("INSTANCE").get(null);
            type.getMethod("setValid").invoke(commands);
            var context = type.getDeclaredField("buildContext");
            context.setAccessible(true);
            SelfTest.check(
                    context.get(commands) instanceof net.minecraft.commands.CommandBuildContext,
                    "PaperCommands.buildContext in the COMMANDS event (MonkeyLib538)");
        } finally {
            running.set(null, false);
            attached.set(null, false);
        }
    }

    /**
     * The handle of the layer's ProtocolLib packets is Mojang's packet object: plugins read it,
     * change its values in place and find changed fields in it (HoloMobHealth).
     */
    private static void packetHandles() throws Exception {
        Class<?> type = Class.forName("com.comphenix.protocol.events.PacketContainer");
        var named = new ClientboundSetEntityDataPacket(
                7, List.of(new SynchedEntityData.DataValue<>(3, EntityDataSerializers.BOOLEAN, true)));
        Object container = type.getMethod("fromPacket", Object.class).invoke(null, named);
        // The server gives a packet's id; there is none here.
        Object packetType = type.getMethod("getType").invoke(container);
        var id = packetType.getClass().getDeclaredField("id");
        id.setAccessible(true);
        id.set(packetType, (int) Nms.encode(named)[0]);

        var handle = type.getMethod("getHandle");
        boolean read = handle.invoke(container) instanceof ClientboundSetEntityDataPacket p
                && p.id() == 7
                && p.packedItems().equals(named.packedItems())
                && handle.invoke(container) == p
                && !(boolean) type.getMethod("isChanged").invoke(container);
        SelfTest.check(read, "PacketContainer.getHandle() is Mojang's packet (HoloMobHealth)");

        var changed = new SynchedEntityData.DataValue<>(3, EntityDataSerializers.BOOLEAN, false);
        ((ClientboundSetEntityDataPacket) handle.invoke(container))
                .packedItems()
                .set(0, changed);
        byte[] body = (byte[]) type.getMethod("encode").invoke(container);
        SelfTest.check(
                Arrays.equals(body, Nms.encode(new ClientboundSetEntityDataPacket(7, List.of(changed)))),
                "a value changed in the handle goes into the packet");

        Object integers = type.getMethod("getIntegers").invoke(container);
        integers.getClass().getMethod("write", int.class, Object.class).invoke(integers, 0, 8);
        SelfTest.check(
                handle.invoke(container) instanceof ClientboundSetEntityDataPacket p
                        && p.id() == 8
                        && p.packedItems().equals(List.of(changed)),
                "a changed field is in the handle");
    }

    /** A command in {@code Commands.upstreamDispatcher}, as CustomCrafting registers its own. */
    @SuppressWarnings("unchecked")
    private static void upstreamCommands() throws Exception {
        var dispatcher = (CommandDispatcher<CommandSourceStack>)
                Commands.class.getField("upstreamDispatcher").get(Nms.server().getCommands());
        boolean none = COMMANDS.isEmpty();
        var node = dispatcher.register(Commands.literal("customcrafting").executes(c -> 7));
        SelfTest.check(
                none
                        && COMMANDS.equals(List.of(node))
                        && dispatcher.getRoot().getChild("give") != null
                        && dispatcher.execute("customcrafting", Nms.server().createCommandSourceStack()) == 7,
                "Commands.upstreamDispatcher has Vanilla's commands and hands a plugin's on (CustomCrafting)");
    }
}
