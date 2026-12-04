// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import dev.soulshale.jvm.abi.Host;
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
    /** False once the server refused a late tree (a server older than ABI 1.12). */
    private static boolean late = true;

    /**
     * Registers native trees for the labels of the command map that have none yet: at load and
     * after a plugin was enabled. Returns whether trees were added.
     */
    static synchronized boolean register() {
        if (execute == null) {
            execute = Native.upcall(Commands.class, "execute", Abi.Fn.CommandFn);
            suggest = Native.upcall(Commands.class, "suggest", Abi.Fn.SuggestFn);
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
                            new CommandTrees.Node(-1, Abi.node.LITERAL, tree.getKey(), 0, null, null, true, 0, permission),
                            new CommandTrees.Node(0, Abi.node.ARGUMENT, "args", Abi.arg.GREEDY_STRING, null, null, true,
                                    number, ""));
                }
                long stride = Abi.CommandNode.SIZE;
                MemorySegment nodes = arena.allocate(stride * shape.size(), 8);
                for (int i = 0; i < shape.size(); i++) {
                    node(arena, nodes.asSlice(stride * i), shape.get(i), number, level);
                }
                MemorySegment spec = arena.allocate(Abi.CommandSpec.LAYOUT);
                spec.set(JAVA_INT, Abi.CommandSpec.size, (int) Abi.CommandSpec.SIZE);
                spec.set(ADDRESS, Abi.CommandSpec.nodes, nodes);
                spec.set(JAVA_LONG, Abi.CommandSpec.count, shape.size());
                spec.set(JAVA_LONG, Abi.CommandSpec.stride, stride);
                spec.set(ADDRESS, Abi.CommandSpec.execute, execute);
                spec.set(ADDRESS, Abi.CommandSpec.suggest, suggest);
                spec.set(ADDRESS, Abi.CommandSpec.user, MemorySegment.NULL);
                int status = Host.register_command(Native.plugin, spec);
                if (status == Abi.status.WRONG_PHASE) {
                    late = false;
                    Native.log(Abi.log_level.WARN, "The server takes no commands after the start (ABI < 1.12): "
                            + "commands registered in onEnable work but are not in the players' command list");
                    break;
                } else if (status == Abi.status.OK) {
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
        n.set(JAVA_INT, Abi.CommandNode.parent, node.parent());
        n.set(JAVA_INT, Abi.CommandNode.kind, node.kind());
        byte[] bytes = node.name().getBytes(StandardCharsets.UTF_8);
        MemorySegment text = arena.allocateFrom(JAVA_BYTE, bytes);
        n.set(ADDRESS, Abi.CommandNode.name + Abi.Str.ptr, text);
        n.set(JAVA_LONG, Abi.CommandNode.name + Abi.Str.len, bytes.length);
        n.set(JAVA_INT, Abi.CommandNode.arg_type, node.kind() == Abi.node.ARGUMENT ? node.argType() : 0);
        if (node.min() != null) {
            n.set(JAVA_INT, Abi.CommandNode.has_min, 1);
            n.set(JAVA_DOUBLE, Abi.CommandNode.min, node.min());
        }
        if (node.max() != null) {
            n.set(JAVA_INT, Abi.CommandNode.has_max, 1);
            n.set(JAVA_DOUBLE, Abi.CommandNode.max, node.max());
        }
        n.set(JAVA_INT, Abi.CommandNode.level, level);
        n.set(JAVA_INT, Abi.CommandNode.executes, node.executes() ? executes : 0);
        n.set(JAVA_INT, Abi.CommandNode.suggests, node.suggests());
        String permission = node.permission();
        if (!permission.isEmpty()) {
            byte[] perm = permission.getBytes(StandardCharsets.UTF_8);
            n.set(ADDRESS, Abi.CommandNode.permission + Abi.Str.ptr, arena.allocateFrom(JAVA_BYTE, perm));
            n.set(JAVA_LONG, Abi.CommandNode.permission + Abi.Str.len, perm.length);
        }
    }

    private static CommandSender sender(MemorySegment rec, long offset) {
        int kind = rec.get(JAVA_INT, offset + Abi.Sender.kind);
        if (kind == Abi.sender.PLAYER) {
            VPlayer p = Layer.server.players.get(Native.uuid(rec.asSlice(offset + Abi.Sender.player, Abi.Uuid.SIZE)));
            if (p != null) {
                return p;
            }
        } else if (kind == Abi.sender.COMMAND_BLOCK) {
            VWorld world = Layer.server.world(rec.get(JAVA_INT, offset + Abi.Sender.world));
            if (world != null) {
                return VSenders.block(world.getBlockAt(
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + Abi.Sender.pos + Abi.Vec3.x)),
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + Abi.Sender.pos + Abi.Vec3.y)),
                        (int) Math.floor(rec.get(JAVA_DOUBLE, offset + Abi.Sender.pos + Abi.Vec3.z))));
            }
        }
        return Layer.server.console;
    }

    private static int execute(MemorySegment user, MemorySegment ctx, MemorySegment invocation, MemorySegment result) {
        MemorySegment previous = Ctx.current();
        Ctx.set(ctx);
        Native.epoch++;
        try {
            MemorySegment inv = invocation.reinterpret(Abi.CommandInvocation.SIZE);
            int number = inv.get(JAVA_INT, Abi.CommandInvocation.command);
            String line = Events.str(inv, Abi.CommandInvocation.line).strip();
            CommandSender who = sender(inv, Abi.CommandInvocation.sender);
            boolean ok;
            if (number == DIAG) {
                String[] words = line.split(" +");
                ok = Diagnostics.run(who, java.util.Arrays.copyOfRange(words, 1, words.length));
            } else if (ownsWorld(ctx)) {
                // A world's callback (the console, /execute, command blocks): on the main thread,
                // which may use every world, as Bukkit commands expect.
                String label = line.split(" ", 2)[0];
                ok = Layer.server.commandMap.getCommand(label) != null;
                Layer.server.scheduler.onMain(() -> dispatch(who, line));
            } else {
                ok = dispatch(who, line);
            }
            result.reinterpret(4).set(JAVA_INT, 0, ok ? 1 : 0);
        } catch (Throwable t) {
            Native.log(Abi.log_level.ERROR, "Command failed: " + Native.trace(t));
            return Abi.status.ERROR;
        } finally {
            Ctx.set(previous);
            Native.epoch++;
        }
        return Abi.status.OK;
    }

    /** Whether a callback's context is a world's (not the global owner's). */
    private static boolean ownsWorld(MemorySegment ctx) {
        return Host.owner_world(ctx, Native.scratch().alloc(4)) == Abi.status.OK;
    }

    /** Runs a command line of the command map; false when it has no such command. */
    static boolean dispatch(CommandSender who, String line) {
        try {
            return Layer.server.commandMap.dispatch(who, line);
        } catch (org.bukkit.command.CommandException e) {
            Native.log(Abi.log_level.ERROR, e.getMessage() + ": " + Native.trace(e.getCause() != null ? e.getCause() : e));
            who.sendMessage("§cAn internal error occurred while attempting to perform this command");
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
            MemorySegment req = request.reinterpret(Abi.SuggestRequest.SIZE);
            int number = req.get(JAVA_INT, Abi.SuggestRequest.provider);
            String remaining = Events.str(req, Abi.SuggestRequest.remaining);
            CommandSender who = sender(req, Abi.SuggestRequest.sender);
            List<String> found;
            String prefix = "";
            if (number > PROVIDERS) {
                found = CommandTrees.suggest(number, who, remaining, req);
            } else if (number >= 1 && number <= LABELS.size()) {
                found = complete(who, LABELS.get(number - 1) + " " + remaining);
                int lastSpace = remaining.lastIndexOf(' ');
                prefix = lastSpace < 0 ? "" : remaining.substring(0, lastSpace + 1);
            } else {
                return Abi.status.OK;
            }
            if (found == null || found.isEmpty()) {
                return Abi.status.OK;
            }
            MemorySegment s = sink.reinterpret(Abi.SuggestSink.SIZE);
            long fn = s.get(ADDRESS, Abi.SuggestSink.add).address();
            MethodHandle add = ADDERS.computeIfAbsent(fn,
                    a -> Native.LINKER.downcallHandle(MemorySegment.ofAddress(a), Abi.Fn.SuggestAddFn));
            MemorySegment state = s.get(ADDRESS, Abi.SuggestSink.state);
            try (Arena arena = Arena.ofConfined()) {
                for (String option : found) {
                    byte[] bytes = (prefix + option).getBytes(StandardCharsets.UTF_8);
                    MemorySegment str = arena.allocate(Abi.Str.LAYOUT);
                    str.set(ADDRESS, Abi.Str.ptr, arena.allocateFrom(JAVA_BYTE, bytes));
                    str.set(JAVA_LONG, Abi.Str.len, bytes.length);
                    add.invokeExact(state, str);
                }
            }
        } catch (Throwable t) {
            Native.log(Abi.log_level.WARN, "Tab completion failed: " + Native.trace(t));
        } finally {
            Ctx.set(previous);
            Native.epoch++;
        }
        return Abi.status.OK;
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
        var fn = Native.upcall(Commands.class, "permission", Abi.Fn.PermissionFn);
        int status = Host.set_permission_provider(Native.plugin, fn, MemorySegment.NULL);
        if (status != Abi.status.OK) {
            Native.log(Abi.log_level.WARN, "Another plugin provides permissions (" + status
                    + "): server commands do not see Bukkit permissions");
        }
    }

    private static int permission(MemorySegment user, MemorySegment uuid, MemorySegment node, MemorySegment out) {
        int answer = Abi.permission.UNDEFINED;
        try {
            VPlayer p = Layer.server.players.get(Native.uuid(uuid));
            if (p != null) {
                String name = Native.string(node).toLowerCase(Locale.ROOT);
                Boolean required = name.startsWith(CommandTrees.REQUIREMENT) ? CommandTrees.requirement(p, name) : null;
                if (required != null) {
                    answer = required ? Abi.permission.ALLOW : Abi.permission.DENY;
                } else if (name.startsWith(NODE)) {
                    answer = mayUse(p, name.substring(NODE.length())) ? Abi.permission.ALLOW : Abi.permission.DENY;
                } else if (p.isPermissionSet(name)) {
                    answer = p.hasPermission(name) ? Abi.permission.ALLOW : Abi.permission.DENY;
                }
            }
        } catch (Throwable t) {
            Native.log(Abi.log_level.WARN, "Permission check failed: " + Native.trace(t));
        }
        out.reinterpret(4).set(JAVA_INT, 0, answer);
        return Abi.status.OK;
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
