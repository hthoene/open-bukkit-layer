// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Bukkit commands on Soulshale. Every label of the command map (aliases, {@code plugin:label}
 * forms and WorldEdit's {@code /set}) gets a native command tree (a literal with one greedy
 * argument; Paper's Brigadier commands their own tree, {@link CommandTrees}) for the console, command blocks and the client's command list and tab completion,
 * as Paper does; labels the server already has (Vanilla's commands) keep the native tree.
 * Labels that appear later (commands registered in {@code onEnable}) are added after each plugin
 * is enabled; the server then sends every player its tree again. A tree is shown to the players
 * who may use the command ({@link Command#testPermissionSilent}, through the permission provider)
 * while its plugin is enabled. Players' commands go through {@code PlayerCommandPreprocessEvent}
 * ({@link Events}), where a Bukkit command takes precedence over a Vanilla one with the same
 * label, as on Paper.
 */
final class Commands {
    private Commands() {}

    /** Number of the layer's own diagnostics command. */
    static final int DIAG = 65_535;
    /** Numbers above this one are {@link CommandTrees}' suggestion providers; labels have the numbers below. */
    static final int PROVIDERS = 32_768;
    /** Permission node prefix of the trees: the provider answers it for the label after it. */
    private static final String NODE = "soulshale-bukkit.command:";
    private static final List<String> LABELS = new ArrayList<>();
    private static final java.util.Set<String> KNOWN = new java.util.HashSet<>();
    private static MemorySegment execute;
    private static MemorySegment suggest;
    /** False once the server refused a late tree. */
    private static boolean late = true;

    /**
     * Registers native trees for the labels of the command map that have none yet: at load and
     * after a plugin was enabled. Returns whether trees were added.
     */
    static synchronized boolean register() {
        if (execute == null) {
            execute = Native.upcall(Commands.class, "execute", SsCommands.Fn.CommandFn);
            suggest = Native.upcall(Commands.class, "suggest", SsCommands.Fn.SuggestFn);
        }
        if (!late) {
            return false;
        }
        Map<String, Integer> trees = new java.util.LinkedHashMap<>();
        for (String label : Layer.server.commandMap.getKnownCommands().keySet()) {
            if (LABELS.size() < PROVIDERS - 1 && label.length() <= 64 && !label.isEmpty()
                    && label.chars().noneMatch(Character::isWhitespace) && KNOWN.add(label)) {
                LABELS.add(label);
                trees.put(label, LABELS.size());
            }
        }
        if (KNOWN.add("vjvm")) {
            trees.put("vjvm", DIAG);
        }
        int added = 0;
        try (Arena arena = Arena.ofConfined()) {
            for (var tree : trees.entrySet()) {
                int number = tree.getValue();
                int level = number == DIAG ? 4 : 0;
                String permission = number == DIAG ? "" : NODE + tree.getKey();
                var brigadier = number == DIAG ? null : PaperCommands.brigadier(command(tree.getKey()));
                List<CommandTrees.Node> shape = brigadier == null ? null
                        : CommandTrees.of(tree.getKey(), brigadier, permission);
                if (shape == null) {
                    shape = List.of(
                            new CommandTrees.Node(-1, SsCommands.node.LITERAL, tree.getKey(), 0, null, null, true, 0, permission),
                            new CommandTrees.Node(0, SsCommands.node.ARGUMENT, "args", SsCommands.arg.GREEDY_STRING, null, null,
                                    true, number, ""));
                }
                long stride = SsCommands.CommandNode.SIZE;
                MemorySegment nodes = arena.allocate(stride * shape.size(), 8);
                for (int i = 0; i < shape.size(); i++) {
                    node(arena, nodes.asSlice(stride * i), shape.get(i), number, level);
                }
                MemorySegment spec = arena.allocate(SsCommands.CommandSpec.LAYOUT);
                spec.set(JAVA_INT, SsCommands.CommandSpec.size, (int) SsCommands.CommandSpec.SIZE);
                spec.set(ADDRESS, SsCommands.CommandSpec.nodes + SsCore.Items.ptr, nodes);
                spec.set(JAVA_LONG, SsCommands.CommandSpec.nodes + SsCore.Items.len, shape.size());
                spec.set(ADDRESS, SsCommands.CommandSpec.execute, execute);
                spec.set(ADDRESS, SsCommands.CommandSpec.suggest, suggest);
                spec.set(ADDRESS, SsCommands.CommandSpec.user, MemorySegment.NULL);
                int status = SsCommands.add(Native.plugin, spec);
                if (status == SsCore.status.WRONG_PHASE) {
                    late = false;
                    Native.log(SsCore.log_level.WARN, "The server takes no commands after the start: "
                            + "commands registered in onEnable work but are not in the players' command list");
                    break;
                } else if (status == SsCore.status.OK) {
                    added++;
                }
            }
        }
        return added > 0;
    }

    /** Sends every online player its command tree again (a plugin was enabled or disabled). */
    static void updateAll() {
        for (org.bukkit.entity.Player p : Layer.server.getOnlinePlayers()) {
            p.updateCommands();
        }
    }

    private static void node(Arena arena, MemorySegment n, CommandTrees.Node node, int executes, int level) {
        n.fill((byte) 0);
        n.set(JAVA_INT, SsCommands.CommandNode.parent, node.parent());
        n.set(JAVA_INT, SsCommands.CommandNode.kind, node.kind());
        byte[] bytes = node.name().getBytes(StandardCharsets.UTF_8);
        MemorySegment text = arena.allocateFrom(JAVA_BYTE, bytes);
        n.set(ADDRESS, SsCommands.CommandNode.name + SsCore.Str.ptr, text);
        n.set(JAVA_LONG, SsCommands.CommandNode.name + SsCore.Str.len, bytes.length);
        n.set(JAVA_INT, SsCommands.CommandNode.arg_type, node.kind() == SsCommands.node.ARGUMENT ? node.argType() : 0);
        if (node.min() != null) {
            n.set(JAVA_INT, SsCommands.CommandNode.has_min, 1);
            n.set(JAVA_DOUBLE, SsCommands.CommandNode.min, node.min());
        }
        if (node.max() != null) {
            n.set(JAVA_INT, SsCommands.CommandNode.has_max, 1);
            n.set(JAVA_DOUBLE, SsCommands.CommandNode.max, node.max());
        }
        n.set(JAVA_INT, SsCommands.CommandNode.level, level);
        n.set(JAVA_INT, SsCommands.CommandNode.executes, node.executes() ? executes : 0);
        n.set(JAVA_INT, SsCommands.CommandNode.suggests, node.suggests());
        String permission = node.permission();
        if (!permission.isEmpty()) {
            byte[] perm = permission.getBytes(StandardCharsets.UTF_8);
            n.set(ADDRESS, SsCommands.CommandNode.permission + SsCore.Str.ptr, arena.allocateFrom(JAVA_BYTE, perm));
            n.set(JAVA_LONG, SsCommands.CommandNode.permission + SsCore.Str.len, perm.length);
        }
    }

    /**
     * The Bukkit sender of a native one; {@code null} for a player, entity or command block the
     * layer does not know (e.g. during a reload): such a command is refused, it never runs as
     * the console.
     */
    static CommandSender sender(MemorySegment rec, long offset) {
        int kind = rec.get(JAVA_INT, offset + SsCommands.Sender.kind);
        if (kind == SsCommands.sender.CONSOLE) {
            return Layer.server.console;
        }
        if (kind == SsCommands.sender.PLAYER) {
            VPlayer p = Layer.server.players.get(Native.uuid(rec.asSlice(offset + SsCommands.Sender.entity, SsCore.Uuid.SIZE)));
            if (p != null) {
                return p;
            }
        } else if (kind == SsCommands.sender.ENTITY) {
            // `/execute as` a non-player entity: the original sender is not known here.
            org.bukkit.entity.Entity e = Layer.server.getEntity(
                    Native.uuid(rec.asSlice(offset + SsCommands.Sender.entity, SsCore.Uuid.SIZE)));
            if (e != null) {
                return VSenders.proxied(Layer.server.console, e);
            }
        } else if (kind == SsCommands.sender.COMMAND_BLOCK) {
            VWorld world = Layer.server.world(rec.get(JAVA_INT, offset + SsCommands.Sender.world + SsCore.WorldHandle.index));
            if (world != null) {
                return VSenders.block(world.getBlockAt(
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + SsCommands.Sender.pos + SsCore.Vec3.x)),
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + SsCommands.Sender.pos + SsCore.Vec3.y)),
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + SsCommands.Sender.pos + SsCore.Vec3.z))));
            }
        }
        return null;
    }

    private static int execute(MemorySegment user, MemorySegment ctx, MemorySegment invocation, MemorySegment result) {
        MemorySegment previous = Ctx.current();
        Ctx.set(ctx);
        Native.epoch++;
        try {
            MemorySegment inv = invocation.reinterpret(SsCommands.CommandInvocation.SIZE);
            int number = inv.get(JAVA_INT, SsCommands.CommandInvocation.command);
            String line = Events.str(inv, SsCommands.CommandInvocation.line).strip();
            CommandSender who = sender(inv, SsCommands.CommandInvocation.sender);
            boolean ok;
            if (who == null) {
                Native.log(SsCore.log_level.WARN, "The command /" + line + " was refused: its sender is unknown");
                ok = false;
            } else if (number == DIAG) {
                String[] words = line.split(" +");
                ok = Diagnostics.run(who, java.util.Arrays.copyOfRange(words, 1, words.length));
            } else {
                // On the main thread, which may use every world, as Bukkit commands expect: the
                // server runs plugin commands (the console's too) without world access.
                String label = line.split(" ", 2)[0];
                ok = Layer.server.commandMap.getCommand(label) != null;
                Layer.server.scheduler.onMain(() -> dispatch(who, line));
            }
            result.reinterpret(4).set(JAVA_INT, 0, ok ? 1 : 0);
        } catch (Throwable t) {
            Native.log(SsCore.log_level.ERROR, "Command failed: " + Native.trace(t));
            return SsCore.status.ERROR;
        } finally {
            Ctx.set(previous);
            Native.epoch++;
        }
        return SsCore.status.OK;
    }

    /** Runs a command line of the command map; false when it has no such command. */
    static boolean dispatch(CommandSender who, String line) {
        try {
            return Layer.server.commandMap.dispatch(who, line);
        } catch (org.bukkit.command.CommandException e) {
            Native.log(SsCore.log_level.ERROR, e.getMessage() + ": " + Native.trace(e.getCause() != null ? e.getCause() : e));
            // Paper's answer to a command that threw (Brigadier's generic failure).
            who.sendMessage(net.kyori.adventure.text.Component.translatable("command.failed",
                    net.kyori.adventure.text.format.NamedTextColor.RED));
            return false;
        }
    }

    private static final org.apache.logging.log4j.Logger COMMAND_LOG = org.apache.logging.log4j.LogManager.getLogger("Minecraft");

    /** A player's Bukkit command: runs on the main thread at the start of the next tick. */
    static void runAsPlayer(VPlayer player, String line) {
        // Through the logging back end, as on Paper: console filters (e.g. AuthMe's for passwords) apply.
        COMMAND_LOG.info(player.getName() + " issued server command: /" + line);
        Layer.server.scheduler.onMain(() -> {
            if (player.isOnline()) {
                dispatch(player, line);
            }
        });
    }

    private static final Map<Long, MethodHandle> ADDERS = new HashMap<>();

    private static int suggest(MemorySegment user, MemorySegment ctx, MemorySegment request, MemorySegment sink) {
        MemorySegment previous = Ctx.current();
        Ctx.set(ctx);
        Native.epoch++;
        try {
            MemorySegment req = request.reinterpret(SsCommands.SuggestRequest.SIZE);
            int number = req.get(JAVA_INT, SsCommands.SuggestRequest.provider);
            String remaining = Events.str(req, SsCommands.SuggestRequest.remaining);
            CommandSender who = sender(req, SsCommands.SuggestRequest.sender);
            if (who == null) {
                return SsCore.status.OK;
            }
            List<String> found;
            String prefix = "";
            if (number > PROVIDERS) {
                found = CommandTrees.suggest(number, who, remaining, req);
            } else if (number >= 1 && number <= LABELS.size()) {
                found = complete(who, LABELS.get(number - 1) + " " + remaining);
                int lastSpace = remaining.lastIndexOf(' ');
                prefix = lastSpace < 0 ? "" : remaining.substring(0, lastSpace + 1);
            } else {
                return SsCore.status.OK;
            }
            if (found == null || found.isEmpty()) {
                return SsCore.status.OK;
            }
            MemorySegment s = sink.reinterpret(SsCore.ListSink.SIZE);
            long fn = s.get(ADDRESS, SsCore.ListSink.push).address();
            MethodHandle add = ADDERS.computeIfAbsent(fn,
                    a -> Native.LINKER.downcallHandle(MemorySegment.ofAddress(a), SsCore.ListSink.PUSH));
            MemorySegment state = s.get(ADDRESS, SsCore.ListSink.state);
            try (Arena arena = Arena.ofConfined()) {
                for (String option : found) {
                    byte[] bytes = (prefix + option).getBytes(StandardCharsets.UTF_8);
                    MemorySegment str = arena.allocate(SsCore.Str.LAYOUT);
                    str.set(ADDRESS, SsCore.Str.ptr, arena.allocateFrom(JAVA_BYTE, bytes));
                    str.set(JAVA_LONG, SsCore.Str.len, bytes.length);
                    add.invokeExact(state, str);
                }
            }
        } catch (Throwable t) {
            Native.log(SsCore.log_level.WARN, "Tab completion failed: " + Native.trace(t));
        } finally {
            Ctx.set(previous);
            Native.epoch++;
        }
        return SsCore.status.OK;
    }

    /**
     * Tab completion as on Paper: {@code AsyncTabCompleteEvent} first (a handler that sets it
     * handled answers), else the command's completer and {@code TabCompleteEvent}.
     */
    private static List<String> complete(CommandSender who, String line) {
        org.bukkit.Location at = who instanceof org.bukkit.entity.Entity e ? e.getLocation() : null;
        var async = new com.destroystokyo.paper.event.server.AsyncTabCompleteEvent(who, "/" + line, true, at);
        Layer.server.pluginManager.callEvent(async);
        if (async.isCancelled()) {
            return List.of();
        }
        if (async.isHandled()) {
            return async.getCompletions();
        }
        List<String> found = Layer.server.commandMap.tabComplete(who, line);
        var event = new org.bukkit.event.server.TabCompleteEvent(who, "/" + line,
                found == null ? new ArrayList<>() : new ArrayList<>(found), true, at);
        Layer.server.pluginManager.callEvent(event);
        return event.isCancelled() ? List.of() : event.getCompletions();
    }

    /** The native permission provider: Bukkit's permissibles (with permission plugins) decide set nodes. */
    static void providePermissions() {
        var fn = Native.upcall(Commands.class, "permission", SsSlots.Fn.PermissionFn);
        int status = SsSlots.permissions(Native.plugin, fn, MemorySegment.NULL);
        if (status != SsCore.status.OK) {
            Native.log(SsCore.log_level.WARN, "Another plugin provides permissions (" + status
                    + "): server commands do not see Bukkit permissions");
        }
    }

    private static int permission(MemorySegment user, MemorySegment uuid, MemorySegment node, MemorySegment out) {
        int answer = SsCommands.permission.UNDEFINED;
        try {
            VPlayer p = Layer.server.players.get(Native.uuid(uuid));
            if (p != null) {
                String name = Native.string(node).toLowerCase(Locale.ROOT);
                Boolean required = name.startsWith(CommandTrees.REQUIREMENT) ? CommandTrees.requirement(p, name) : null;
                if (required != null) {
                    answer = required ? SsCommands.permission.ALLOW : SsCommands.permission.DENY;
                } else if (name.startsWith(NODE)) {
                    answer = mayUse(p, name.substring(NODE.length())) ? SsCommands.permission.ALLOW : SsCommands.permission.DENY;
                } else if (p.isPermissionSet(name) || Layer.server.pluginManager.getPermission(name) != null) {
                    // a registered permission's default counts too (Paper's minecraft.command.list is for operators)
                    answer = p.hasPermission(name) ? SsCommands.permission.ALLOW : SsCommands.permission.DENY;
                }
            }
        } catch (Throwable t) {
            Native.log(SsCore.log_level.WARN, "Permission check failed: " + Native.trace(t));
        }
        out.reinterpret(4).set(JAVA_INT, 0, answer);
        return SsCore.status.OK;
    }

    /** Paper's {@code canUse} of a Bukkit command tree: known, its plugin enabled, permitted. */
    private static boolean mayUse(VPlayer p, String label) {
        Command c = Layer.server.commandMap.getCommand(label);
        if (c == null || c instanceof org.bukkit.command.PluginIdentifiableCommand pc && !pc.getPlugin().isEnabled()) {
            return false;
        }
        return c.testPermissionSilent(p);
    }

    /** The command a label names, if Bukkit has one. */
    static Command command(String label) {
        return Layer.server.commandMap.getCommand(label.toLowerCase(Locale.ROOT));
    }
}
