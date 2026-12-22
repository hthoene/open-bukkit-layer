// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.io.IOException;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import org.openbukkit.abi.SoulCore;
import org.openbukkit.abi.SoulInventories;
import org.openbukkit.abi.SoulItems;
import org.openbukkit.abi.SoulMenuStorage;
import org.openbukkit.jvm.Native;

/** A view outlives its viewers. Only collection of its last alias, or layer shutdown, ends ownership. */
final class VirtualStorage {
    record Block(long world, int x, int y, int z, int identity) {}

    private final Map<Block, WeakReference<VCustomInventory>> blocks =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private final ReferenceQueue<VCustomInventory> collected = new ReferenceQueue<>();
    private final Set<Lease> leases = ConcurrentHashMap.newKeySet();
    private final Set<Lease> pending = ConcurrentHashMap.newKeySet();
    private VScheduler.Task sweep;

    private static final class Lease extends WeakReference<VCustomInventory> {
        final long handle;
        final Block block;
        int returned;

        Lease(VCustomInventory storage, long handle, ReferenceQueue<VCustomInventory> queue) {
            super(storage, queue);
            this.handle = handle;
            block = storage.block;
        }
    }

    synchronized VCustomInventory reserve(Block key, VBlockInventory owner) {
        var old = blocks.get(key);
        var storage = old == null ? null : old.get();
        if (storage == null) {
            storage = VCustomInventory.create(owner.type, owner.contentsSize(), null, null);
            storage.virtual = true;
            storage.block = key;
            blocks.remove(key);
            blocks.put(key, new WeakReference<>(storage));
        }
        return storage;
    }

    synchronized void retain(VCustomInventory storage, long handle) {
        Ctx.check(SoulMenuStorage.track(Native.plugin, handle), "track virtual inventory");
        leases.add(new Lease(storage, handle, collected));
        if (sweep == null) sweep = Layer.server.scheduler.sync(null, this::collect, 40, 40, VScheduler.GLOBAL);
    }

    private void collect() {
        while (collected.poll() instanceof Lease lease) pending.add(lease);
        for (Lease lease : pending) {
            if (finish(lease, false)) pending.remove(lease);
        }
        synchronized (this) {
            if (leases.isEmpty() && sweep != null) {
                sweep.cancel();
                sweep = null;
            }
        }
    }

    void shutdown() {
        if (leases.isEmpty()) return;
        for (var player : Layer.server.players.values()) {
            var view = player.openView;
            if (view != null && (view.backing != null && view.backing.virtual || view.fallback != null))
                player.closeInventory();
        }
        for (Lease lease : List.copyOf(leases)) {
            if (!finish(lease, true))
                Native.log(SoulCore.LOG_LEVEL_ERROR, "Virtual inventory still in use at shutdown: " + lease.handle);
        }
    }

    record Deposit(int slot, int amount, UUID owner) {
        static Deposit parse(String line) {
            String[] parts = line.split(" ");
            String id = parts[2];
            UUID owner = new UUID(Long.parseUnsignedLong(id, 0, 16, 16), Long.parseUnsignedLong(id, 16, 32, 16));
            return new Deposit(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), owner);
        }
    }

    private boolean finish(Lease lease, boolean stopping) {
        try {
            String lines = Native.readString(buf -> SoulMenuStorage.deposits(Native.plugin, lease.handle, buf));
            if (lines == null) return false; // The host may still be unwinding a close event.
            List<Deposit> deposits = lines.lines().map(Deposit::parse).toList();
            while (lease.returned < deposits.size()) {
                Deposit deposit = deposits.get(lease.returned);
                String stack = portion(lease.handle, deposit);
                if (stopping || !give(deposit.owner, stack, null)) save(directory(deposit.owner), stack);
                lease.returned++;
            }
            Ctx.check(SoulInventories.release_container(Native.plugin, lease.handle), "release virtual inventory");
            leases.remove(lease);
            if (lease.block != null)
                blocks.computeIfPresent(lease.block, (key, value) -> value.get() == null ? null : value);
            return true;
        } catch (IOException | RuntimeException ex) {
            Native.log(SoulCore.LOG_LEVEL_ERROR, "Returning virtual inventory: " + ex);
            return false;
        }
    }

    private static String portion(long handle, Deposit deposit) {
        var out = Native.scratch().alloc(8);
        Ctx.check(SoulInventories.container_slot(Native.plugin, handle, deposit.slot, out), "read deposit");
        long stack = out.get(JAVA_LONG, 0);
        try {
            Ctx.check(SoulItems.set_count(Native.plugin, stack, deposit.amount), "deposit size");
            String item = Api.snbt(stack);
            if (item.isEmpty()) throw new IllegalStateException("Empty deposit");
            return item;
        } finally {
            Api.release(stack);
        }
    }

    private static final class RetryAfterSave extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static boolean give(UUID player, String item, UUID receipt) {
        if (receipt == null && !Layer.server.players.containsKey(player)) return false;
        long stack = Api.stack(item);
        if (stack == SoulCore.ITEM_STACK_EMPTY) {
            if (receipt != null) throw new IllegalStateException("Unreadable saved deposit " + receipt);
            return false;
        }
        try {
            var s = Native.scratch();
            var out = s.alloc(4);
            if (receipt != null) {
                int status = SoulMenuStorage.restore_saved(Ctx.current(), s.uuid(player), stack, s.uuid(receipt), out);
                if (status == SoulCore.STATUS_DENIED) throw new RetryAfterSave();
                Ctx.check(status, "restore saved deposit " + receipt);
                return out.get(JAVA_INT, 0) != 0;
            }
            return SoulMenuStorage.restore(Ctx.current(), s.uuid(player), stack, out) == SoulCore.STATUS_OK
                    && out.get(JAVA_INT, 0) != 0;
        } finally {
            Api.release(stack);
        }
    }

    private static Path directory(UUID player) {
        return Path.of(System.getProperty("openbukkit.jvm.dir"), "menu-returns", player.toString());
    }

    static void save(Path folder, String item) throws IOException {
        Files.createDirectories(folder);
        Path file = Files.createTempFile(folder, "deposit-", ".tmp");
        Files.writeString(file, item);
        Files.move(file, file.resolveSibling(file.getFileName() + ".pending"), StandardCopyOption.ATOMIC_MOVE);
    }

    /** Main thread only. Resolve the last receipt before allowing another to replace it. */
    static void deliver(Path folder, BiPredicate<UUID, String> give) throws IOException {
        Path active = null;
        var pending = new java.util.ArrayList<Path>();
        try (var files = Files.newDirectoryStream(folder)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.endsWith(".returning")) {
                    if (active != null) throw new IOException("Multiple active returns in " + folder);
                    active = file;
                } else if (name.endsWith(".pending")) {
                    pending.add(file);
                } else if (name.endsWith(".claimed")) {
                    Native.log(SoulCore.LOG_LEVEL_ERROR, "Legacy deposit without receipt, check manually: " + file);
                }
            }
        }
        if (active != null) {
            String name = active.getFileName().toString();
            UUID receipt = UUID.fromString(name.substring(0, name.length() - ".returning".length()));
            settle(active, receipt, give);
        }
        for (Path file : pending) {
            UUID receipt = UUID.randomUUID();
            Path claim = Files.move(file, folder.resolve(receipt + ".returning"), StandardCopyOption.ATOMIC_MOVE);
            settle(claim, receipt, give);
        }
    }

    private static void settle(Path claim, UUID receipt, BiPredicate<UUID, String> give) throws IOException {
        // Only a definite "no room" permits requeueing. An interrupted call keeps its ID.
        if (give.test(receipt, Files.readString(claim))) Files.delete(claim);
        else Files.move(claim, claim.resolveSibling(receipt + ".pending"), StandardCopyOption.ATOMIC_MOVE);
    }

    static void joined(UUID player) {
        if (!SoulMenuStorage.available()) return;
        Path folder = directory(player);
        if (!Files.isDirectory(folder)) return;
        VPlayer session = Layer.server.players.get(player);
        if (session != null) Layer.server.scheduler.onMain(() -> deliverOnline(folder, player, session, 1));
    }

    private static void deliverOnline(Path folder, UUID player, VPlayer session, int delay) {
        if (Layer.server.players.get(player) != session) return;
        try {
            if (SoulMenuStorage.hostMinor() < 1) throw new IOException("Saved deposits require menu_storage 1.1");
            deliver(folder, (receipt, stack) -> give(player, stack, receipt));
        } catch (RetryAfterSave retry) {
            // Leave the active receipt in place until the joint save has finished.
            Layer.server.scheduler.sync(
                    null,
                    () -> deliverOnline(folder, player, session, Math.min(40, delay * 2)),
                    delay,
                    0,
                    VScheduler.GLOBAL);
        } catch (IOException | RuntimeException ex) {
            Native.log(SoulCore.LOG_LEVEL_ERROR, "Delivering virtual inventory: " + ex);
        }
    }
}
