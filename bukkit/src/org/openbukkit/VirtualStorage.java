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
import java.util.function.Predicate;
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
            storage = VCustomInventory.create(owner.type, owner.getSize(), null, null);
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
                Native.log(SoulCore.log_level.ERROR, "Virtual inventory still in use at shutdown: " + lease.handle);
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
                if (stopping || !give(deposit.owner, stack)) save(directory(deposit.owner), stack);
                lease.returned++;
            }
            Ctx.check(SoulInventories.release_container(Native.plugin, lease.handle), "release virtual inventory");
            leases.remove(lease);
            if (lease.block != null)
                blocks.computeIfPresent(lease.block, (key, value) -> value.get() == null ? null : value);
            return true;
        } catch (IOException | RuntimeException ex) {
            Native.log(SoulCore.log_level.ERROR, "Returning virtual inventory: " + ex);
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

    private static boolean give(UUID player, String item) {
        if (!Layer.server.players.containsKey(player)) return false;
        long stack = Api.stack(item);
        if (stack == SoulCore.item_stack.EMPTY) return false;
        try {
            var s = Native.scratch();
            var out = s.alloc(4);
            return SoulMenuStorage.restore(Ctx.current(), s.uuid(player), stack, out) == SoulCore.status.OK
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

    /** Claim before giving. A failed delivery is retryable; failed cleanup cannot give twice. */
    static void deliver(Path folder, Predicate<String> give) throws IOException {
        if (!Files.isDirectory(folder)) return;
        try (var files = Files.newDirectoryStream(folder, "*.pending")) {
            for (Path file : files) {
                String item = Files.readString(file);
                Path claim = file.resolveSibling(file.getFileName() + ".claimed");
                Files.move(file, claim, StandardCopyOption.ATOMIC_MOVE);
                boolean given = false;
                try {
                    given = give.test(item);
                } finally {
                    if (given) Files.delete(claim);
                    else Files.move(claim, file, StandardCopyOption.ATOMIC_MOVE);
                }
            }
        }
    }

    static void joined(UUID player) {
        if (!SoulMenuStorage.available()) return;
        Path folder = directory(player);
        if (!Files.isDirectory(folder)) return;
        Layer.server.scheduler.onMain(() -> {
            try {
                deliver(folder, stack -> give(player, stack));
            } catch (IOException ex) {
                Native.log(SoulCore.log_level.ERROR, "Delivering virtual inventory: " + ex);
            }
        });
    }
}
