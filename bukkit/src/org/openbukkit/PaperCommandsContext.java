// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

/**
 * {@code PaperCommands.getBuildContext()} (CommandAPI calls it on {@code PaperCommands.INSTANCE}),
 * inherited from here so that {@code PaperCommands}' own members name no Minecraft class: plugin
 * managers (PlugManX) list its fields and methods by reflection, also when NMS mode is off and
 * Minecraft's classes are not there.
 */
public interface PaperCommandsContext {
    /** Mojang's build context of the server's enabled features, as its commands have it (NMS mode). */
    default net.minecraft.commands.CommandBuildContext getBuildContext() {
        NmsMode.require("PaperCommands.getBuildContext");
        return (net.minecraft.commands.CommandBuildContext) PaperCommands.buildContext();
    }
}
