// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * {@code dispatchCommand} of a Vanilla command as on Paper: it runs at once, on the owner of the
 * sender's world (the console: the overworld), so the next line sees what it did
 * ({@code soulshale.commands.run}). Inside a callback that owns the world it runs there; an
 * async task waits for the world's owner; anywhere else (a read-only event view, a world the
 * context does not own, a foreign thread) it is queued for the world's owner with the same
 * sender. The sender never changes: only the console's own lines run as the console, a
 * player's always with its own permissions, as on Paper.
 */
final class VanillaDispatch {
    private VanillaDispatch() {}

    private static final Logger LOG = Logger.getLogger("Open Bukkit Layer");

    /** The answer of {@link #runHere} when the line has to be queued. */
    private static final int QUEUE = -1;

    /** Runs {@code line} for {@code sender}; whether a command of that name exists. */
    static boolean run(CommandSender sender, String line) {
        String command = line.startsWith("/") ? line.substring(1) : line;
        int world = 0;
        int kind = SoulCommands.sender.CONSOLE;
        if (sender instanceof Entity e && !(e.getWorld() instanceof VWorld)
                || sender instanceof BlockCommandSender b && !(b.getBlock().getWorld() instanceof VWorld)) {
            return refuse(sender, command);
        }
        UUID entity = null;
        double x = 0;
        double y = 0;
        double z = 0;
        if (sender instanceof Entity e && e.getWorld() instanceof VWorld w) {
            world = w.id;
            kind = e instanceof Player ? SoulCommands.sender.PLAYER : SoulCommands.sender.ENTITY;
            entity = e.getUniqueId();
            Location at = e.getLocation();
            x = at.getX();
            y = at.getY();
            z = at.getZ();
        } else if (sender instanceof BlockCommandSender b && b.getBlock().getWorld() instanceof VWorld w) {
            Block block = b.getBlock();
            world = w.id;
            kind = SoulCommands.sender.COMMAND_BLOCK;
            x = block.getX() + 0.5;
            y = block.getY() + 0.5;
            z = block.getZ() + 0.5;
        }
        int ran = QUEUE;
        if (Ctx.current().address() != 0) {
            ran = runHere(world, kind, entity, x, y, z, command);
        } else if (Ctx.asyncTask()) {
            int w = world;
            int k = kind;
            UUID id = entity;
            double px = x;
            double py = y;
            double pz = z;
            ran = Layer.server.scheduler.onWorldAndWait(world, () -> runHere(w, k, id, px, py, pz, command));
        }
        if (ran != QUEUE) {
            return ran != 0;
        }
        if (kind == SoulCommands.sender.CONSOLE) {
            var s = Native.scratch();
            return SoulCommands.run_console(Native.plugin, s.str(command)) == SoulCore.status.OK;
        }
        if (Ctx.asyncTask()) {
            // It waited for the world's owner already: the sender is not in that world.
            return refuse(sender, command);
        }
        int w = world;
        int k = kind;
        UUID id = entity;
        double px = x;
        double py = y;
        double pz = z;
        Layer.server.scheduler.onWorld(world, () -> {
            if (runHere(w, k, id, px, py, pz, command) == QUEUE) {
                refuse(sender, command);
            }
        });
        return true;
    }

    /** A line that cannot run as its sender does not run (never as the console instead). */
    private static boolean refuse(CommandSender sender, String line) {
        LOG.warning("Open Bukkit Layer: the command /" + line + " of " + sender.getName()
                + " did not run: the sender is not in a loaded world");
        return false;
    }

    /**
     * Runs the line in the current context: 1 for a known command, 0, or {@link #QUEUE}. The
     * arguments live in their own arena: callbacks the command fires reuse the thread's scratch.
     */
    private static int runHere(int world, int kind, UUID entity, double x, double y, double z, String line) {
        try (Arena arena = Arena.ofConfined()) {
            long handleBits = Api.handle(world);
            MemorySegment handle = arena.allocate(SoulCore.WorldHandle.SIZE, 8);
            MemorySegment.copy(Native.scratch().world(handleBits), 0, handle, 0, SoulCore.WorldHandle.SIZE);
            MemorySegment sender = arena.allocate(SoulCommands.Sender.SIZE, 8);
            sender.set(JAVA_INT, SoulCommands.Sender.size, (int) SoulCommands.Sender.SIZE);
            sender.set(JAVA_INT, SoulCommands.Sender.kind, kind);
            if (entity != null) {
                sender.set(JAVA_LONG, SoulCommands.Sender.entity + SoulCore.Uuid.hi, entity.getMostSignificantBits());
                sender.set(JAVA_LONG, SoulCommands.Sender.entity + SoulCore.Uuid.lo, entity.getLeastSignificantBits());
            }
            MemorySegment.copy(handle, 0, sender, SoulCommands.Sender.world, SoulCore.WorldHandle.SIZE);
            sender.set(JAVA_DOUBLE, SoulCommands.Sender.pos + SoulCore.Vec3.x, x);
            sender.set(JAVA_DOUBLE, SoulCommands.Sender.pos + SoulCore.Vec3.y, y);
            sender.set(JAVA_DOUBLE, SoulCommands.Sender.pos + SoulCore.Vec3.z, z);
            byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
            MemorySegment data = arena.allocate(Math.max(bytes.length, 1));
            MemorySegment.copy(bytes, 0, data, JAVA_BYTE, 0, bytes.length);
            MemorySegment str = arena.allocate(SoulCore.Str.SIZE, 8);
            str.set(ADDRESS, SoulCore.Str.ptr, data);
            str.set(JAVA_LONG, SoulCore.Str.len, bytes.length);
            MemorySegment out = arena.allocate(SoulCommands.CommandResult.SIZE, 8);
            int status = SoulCommands.run(Ctx.current(), handle, sender, str, out);
            return switch (status) {
                case SoulCore.status.OK -> out.get(JAVA_INT, SoulCommands.CommandResult.known) != 0 ? 1 : 0;
                case SoulCore.status.WRONG_OWNER, SoulCore.status.NOT_FOUND, SoulCore.status.WRONG_PHASE -> QUEUE;
                default -> {
                    LOG.warning("Open Bukkit Layer: the command /" + line + " did not run: " + Native.lastError());
                    yield 0;
                }
            };
        }
    }
}
