// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsCommands;
import dev.soulshale.jvm.abi.SsCore;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.util.permissions.DefaultPermissions;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Bukkit's permissions of the server's Minecraft commands, as a Paper server has them: one
 * {@code minecraft.command.<name>} per command of the server's command tree (the server checks
 * its commands by them, so permission plugins grant or deny them), under {@code minecraft.command}
 * and the root {@code minecraft} with Bukkit's other Minecraft permissions.
 */
final class VanillaPermissions {
    private VanillaPermissions() {}

    private static final String PREFIX = "minecraft.command.";

    /** commands 2.2 {@code server_commands}: not in the pinned bindings yet. */
    private static final class ServerCommands {
        static final MethodHandle H = Native.link(Native.table(SsCommands.NAME, SsCommands.MAJOR, 2), 56,
                FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS), false);
        static final long PERMISSION = 24;
        static final long LEVEL = 40;
    }

    /** Registers them; on a server without the command list only Bukkit's fixed ones. */
    static void register() {
        Map<String, PermissionDefault> commands = new LinkedHashMap<>();
        try {
            Native.forEach(sink -> {
                try {
                    return (int) ServerCommands.H.invokeExact(Native.plugin, sink);
                } catch (Throwable t) {
                    throw Native.rethrow(t);
                }
            }, rec -> {
                String node = Native.string(rec.asSlice(ServerCommands.PERMISSION, SsCore.Str.SIZE));
                if (node.startsWith(PREFIX)) {
                    boolean everyone = rec.get(JAVA_INT, ServerCommands.LEVEL) == 0 && !PAPER_OP.contains(node);
                    commands.merge(node, everyone ? PermissionDefault.TRUE : PermissionDefault.OP,
                            (a, b) -> a == PermissionDefault.TRUE ? a : b);
                }
            });
        } catch (UnsupportedOperationException e) {
            Native.log(SsCore.log_level.DEBUG, "The server lists no commands: no minecraft.command.<name> permissions");
        }
        Permission root = DefaultPermissions.registerPermission("minecraft",
                "Gives the user all of Minecraft's commands and utilities", PermissionDefault.OP);
        Permission command = DefaultPermissions.registerPermission("minecraft.command",
                "Gives the user all of Minecraft's commands", PermissionDefault.OP, root);
        DefaultPermissions.registerPermission("minecraft.admin.command_feedback",
                "Shows the user the commands others run when command feedback is on", PermissionDefault.OP, command);
        DefaultPermissions.registerPermission(PREFIX + "selector",
                "Allows the user to use entity selectors", PermissionDefault.OP, command);
        for (var e : commands.entrySet()) {
            DefaultPermissions.registerPermission(e.getKey(),
                    "Allows the user to use /" + e.getKey().substring(PREFIX.length()), e.getValue(), command);
        }
        DefaultPermissions.registerPermission("minecraft.commandblock",
                "Allows the user to use command blocks", PermissionDefault.OP, root);
        DefaultPermissions.registerPermission("minecraft.debugstick",
                "Allows the user to use the debug stick in creative mode", PermissionDefault.OP, root);
        DefaultPermissions.registerPermission("minecraft.debugstick.always",
                "Allows the user to use the debug stick in every game mode", PermissionDefault.FALSE);
        DefaultPermissions.registerPermission("minecraft.nbt.copy",
                "Allows the user to copy blocks with their data in creative mode", PermissionDefault.TRUE, root);
        DefaultPermissions.registerPermission("minecraft.nbt.place",
                "Allows the user to place blocks with restricted data in creative mode", PermissionDefault.OP, root);
        command.recalculatePermissibles();
        root.recalculatePermissibles();
        // Paper's /paper command registers its node and one per subcommand (operators by default)
        var pm = org.bukkit.Bukkit.getPluginManager();
        for (String sub : PAPER_SUBCOMMANDS) {
            String node = sub.isEmpty() ? "bukkit.command.paper" : "bukkit.command.paper." + sub;
            if (pm.getPermission(node) == null) {
                pm.addPermission(new Permission(node, PermissionDefault.OP));
            }
        }
    }

    /** Commands everyone may run in Vanilla whose permission Paper still gives operators only. */
    private static final java.util.Set<String> PAPER_OP = java.util.Set.of(PREFIX + "list", PREFIX + "random");

    /** The subcommands of Paper's /paper command, each with a permission node ("" is the command's own). */
    private static final java.util.List<String> PAPER_SUBCOMMANDS = java.util.List.of("", "heap", "entity", "reload", "version",
            "dumpplugins", "syncloadinfo", "dumpitem", "mobcaps", "playermobcaps", "dumplisteners", "fixlight", "debug",
            "chunkinfo", "holderinfo");
}
