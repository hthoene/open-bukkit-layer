// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

/** The layer's classes before and once NMS mode runs, as plugins meet them while the server starts (#2356). */
final class LayerStartSelfTest {
    private LayerStartSelfTest() {}

    static void run() throws Exception {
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
}
