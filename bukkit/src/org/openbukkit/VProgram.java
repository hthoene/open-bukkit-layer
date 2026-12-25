// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.openbukkit.abi.SoulCommands;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.jvm.Native;

/**
 * A program another plugin runs commands for (commands 1.16): an agent, a web panel, a chat bridge.
 * A plain {@link CommandSender} as Paper's {@code Bukkit.createCommandSender} gives, neither the
 * console nor a player, but with the program's own name and rights ({@link ProgramPermissions})
 * instead of the console's. Its messages are the program's output, from any thread; the server
 * drops what comes once the line has ended or the program is closed.
 */
abstract class VProgram extends VSenders.Trusted {
    /** The latest programs: one keeps its sender. */
    private static final int KEPT = 64;

    private static final Map<Long, VProgram> SENDERS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, VProgram> eldest) {
            return size() > KEPT;
        }
    };

    /** How long the end of the line waits for the first message of a command that sent none itself. */
    private static final long SILENT_NANOS = TimeUnit.SECONDS.toNanos(2);
    /** After this long without another message such a command has said everything. */
    private static final long QUIET_NANOS = TimeUnit.MILLISECONDS.toNanos(250);

    private static final int CHECK_MILLIS = 50;

    private long id;
    private String name;
    private ProgramPermissions perm;
    /** Its messages so far, and when the last one came. */
    private int messages;

    private long lastMessage;

    /** The sender of the program {@code id}; null when no line of it runs any more. */
    static VProgram of(long id) {
        if (id == 0) {
            return null;
        }
        synchronized (SENDERS) {
            VProgram known = SENDERS.get(id);
            if (known != null) {
                return known;
            }
        }
        // Asked without the lock, as every call of the server.
        String name = Native.readString(out -> SoulCommands.sender_name(Native.plugin, id, out));
        if (name == null) {
            return null;
        }
        VProgram made = Impl.create(VProgram.class);
        made.id = id;
        made.name = name;
        made.perm = new ProgramPermissions(id);
        synchronized (SENDERS) {
            VProgram other = SENDERS.putIfAbsent(id, made);
            return other != null ? other : made;
        }
    }

    long id() {
        return id;
    }

    /**
     * Lets the end of the program's line wait for a command that runs later; the returned action
     * ends that. A command that has sent nothing until then probably answers from another thread
     * (LuckPerms does all its work there): the line waits a little for that.
     */
    Runnable hold() {
        long hold;
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_LONG);
            if (SoulCommands.hold_answer(Native.plugin, id, out) != SoulCore.STATUS_OK) {
                return () -> {};
            }
            hold = out.get(JAVA_LONG, 0);
        }
        int before = messages();
        return () -> {
            if (messages() == before) {
                releaseLater(hold, before, System.nanoTime());
            } else {
                SoulCommands.release_answer(Native.plugin, hold);
            }
        };
    }

    private void releaseLater(long hold, int before, long since) {
        CompletableFuture.delayedExecutor(CHECK_MILLIS, TimeUnit.MILLISECONDS).execute(() -> {
            boolean over;
            synchronized (this) {
                over = messages == before
                        ? System.nanoTime() - since >= SILENT_NANOS
                        : System.nanoTime() - lastMessage >= QUIET_NANOS;
            }
            if (over) {
                SoulCommands.release_answer(Native.plugin, hold);
            } else {
                releaseLater(hold, before, since);
            }
        });
    }

    /**
     * Runs a line that a plugin dispatches for the program, also one of a Bukkit command, through
     * the server: only that knows which commands the program was given.
     */
    boolean dispatch(String line) {
        return CommandOrder.run(() -> VanillaDispatch.run(this, "/" + line, false));
    }

    private synchronized int messages() {
        return messages;
    }

    /** The program gets a message now, from here or from a command of the server. */
    synchronized void answered() {
        messages++;
        lastMessage = System.nanoTime();
    }

    /** One message, without colours: the server hands the program plain text. */
    @Override
    public void sendMessage(String message) {
        if (message == null) {
            return;
        }
        // The server takes one line break off the end.
        byte[] line = (org.bukkit.ChatColor.stripColor(message) + "\n").getBytes(StandardCharsets.UTF_8);
        withText(line, text -> SoulCommands.answer(Native.plugin, id, text));
        answered();
    }

    @Override
    public void sendMessage(Component message) {
        if (message != null) {
            sendMessage(Texts.console(message));
        }
    }

    static int withText(byte[] bytes, ToIntFunction<MemorySegment> call) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment text = arena.allocate(SoulCore.Str.SIZE, 8);
            text.set(ADDRESS, SoulCore.Str.ptr, arena.allocateFrom(JAVA_BYTE, bytes));
            text.set(JAVA_LONG, SoulCore.Str.len, bytes.length);
            return call.applyAsInt(text);
        }
    }

    /** What the server answers for a permission of the program {@code id}; false once its line has ended. */
    static boolean asks(long id, String node) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment out = arena.allocate(JAVA_INT);
            int status = withText(
                    node.getBytes(StandardCharsets.UTF_8),
                    text -> SoulCommands.sender_has_permission(Native.plugin, id, text, out));
            return status == SoulCore.STATUS_OK && out.get(JAVA_INT, 0) != 0;
        }
    }

    @Override
    org.bukkit.permissions.PermissibleBase perm() {
        return perm;
    }

    @Override
    public boolean isOp() {
        return perm.isOp();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Component name() {
        return Component.text(name);
    }
}
