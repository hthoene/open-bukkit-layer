// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.ADDRESS;

import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import dev.vanillite.nms.Nms;
import dev.vanillite.nms.NmsHost;
import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;


/**
 * The layer's side of NMS mode: Vanillite's state and effects for the shadow server, through
 * the layer's API objects and the plugin ABI. Loaded only in NMS mode (it links Mojang's and the
 * NMS module's classes).
 */
final class NmsBridge implements NmsHost {
    private NmsBridge() {}

    private static final NmsBridge INSTANCE = new NmsBridge();
    /** The layer's serialized thread (Bukkit's main thread): the one running the callbacks. */
    static volatile Thread serverThread;

    static void bootstrap() {
        Nms.bootstrap(INSTANCE);
    }

    static List<String> start() throws Exception {
        serverThread = Thread.currentThread();
        var s = Native.scratch();
        MemorySegment dir = s.strBuf(4096);
        int status = Host.data_packs(Native.plugin, dir, Native.sink(s));
        if (status != Abi.status.OK) {
            return List.of("the server does not list its data packs (status " + status + ")");
        }
        String ids = Native.sunk();
        List<String> packs = ids.isEmpty() ? List.of() : Arrays.asList(ids.split("\n"));
        return Nms.start(Path.of(Native.string(dir, true)), packs);
    }

    static Object handle(VEntity entity) {
        if (entity instanceof VPlayer p) {
            net.minecraft.server.level.ServerPlayer mirror = Nms.player(p.getUniqueId());
            if (mirror == null) {
                // After quit (as on Paper): the last mirror, for plugin tasks that still run.
                if (p.nmsHandle != null) {
                    return p.nmsHandle;
                }
                throw new IllegalStateException("CraftPlayer.getHandle: " + p.getName() + " is offline");
            }
            p.nmsHandle = mirror;
            return mirror;
        }
        Location at = entity.getLocation();
        net.minecraft.world.entity.Entity mirror = Nms.entity(new NmsHost.Entity(entity.getUniqueId(),
                entity.getType().getKey().toString(), entity.getEntityId(), ((VWorld) at.getWorld()).dimensionKey(),
                at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch()));
        if (mirror == null) {
            throw new UnsupportedOperationException("CraftEntity.getHandle: no Mojang class for " + entity.getType());
        }
        return mirror;
    }

    static Object level(VWorld world) {
        return Nms.level(world.dimensionKey());
    }

    static Object server() {
        return Nms.server();
    }

    static Object commandSource(org.bukkit.command.CommandSender sender) {
        if (sender instanceof VPlayer p) {
            return ((net.minecraft.server.level.ServerPlayer) handle(p)).createCommandSourceStack();
        }
        return Nms.server().createCommandSourceStack();
    }

    static Object blockState(int id) {
        return net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY.byId(id);
    }

    static Object toMojang(org.bukkit.inventory.ItemStack stack) {
        return dev.vanillite.nms.Values.item(stack == null ? "" : VItemStack.snbt(stack));
    }

    static org.bukkit.inventory.ItemStack toBukkit(Object stack) {
        String snbt = dev.vanillite.nms.Values.snbt((net.minecraft.world.item.ItemStack) stack);
        return snbt.isEmpty() ? VItemStack.empty() : VItemStack.fromSnbt(snbt);
    }

    static void joined(UUID player) {
        Nms.player(player);
    }

    static void quit(UUID player) {
        Nms.quit(player);
    }

    @Override
    public void log(int level, String message) {
        Native.log(level == ERROR ? Abi.log_level.ERROR : level == WARN ? Abi.log_level.WARN : Abi.log_level.INFO,
                "[NMS] " + message);
    }

    @Override
    public boolean isServerThread() {
        return Thread.currentThread() == serverThread || !Ctx.current.equals(MemorySegment.NULL);
    }

    @Override
    public int reserveEntityIds(int count) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(Host.entity_ids_reserve(Native.plugin, count, out), "entity_ids_reserve");
        return out.get(JAVA_INT, 0);
    }

    @Override
    public void sendPacket(UUID player, byte[] body) {
        var s = Native.scratch();
        MemorySegment data = s.alloc(Math.max(body.length, 1));
        MemorySegment.copy(body, 0, data, JAVA_BYTE, 0, body.length);
        MemorySegment bytes = s.alloc(Abi.Bytes.SIZE);
        bytes.set(ADDRESS, Abi.Bytes.ptr, data);
        bytes.set(JAVA_LONG, Abi.Bytes.len, body.length);
        Host.packet_send(Native.plugin, s.uuid(player), bytes, 0);
    }

    @Override
    public void kick(UUID player, String reasonJson) {
        var s = Native.scratch();
        Host.player_kick(Native.plugin, s.uuid(player), s.str(reasonJson), Abi.text_format.JSON);
    }

    @Override
    public List<NmsHost.World> worlds() {
        List<NmsHost.World> out = new ArrayList<>();
        for (org.bukkit.World w : Layer.server.getWorlds()) {
            String key = ((VWorld) w).dimensionKey();
            out.add(new NmsHost.World(key, key));
        }
        return out;
    }

    @Override
    public NmsHost.Player player(UUID uuid) {
        VPlayer p = Layer.server.players.get(uuid);
        if (p == null) {
            return null;
        }
        Location at;
        try {
            at = p.getLocation();
        } catch (RuntimeException e) {
            at = new Location(p.getWorld(), 0, 0, 0);
        }
        int mode;
        int ping;
        try {
            mode = p.getGameMode().getValue();
            ping = p.getPing();
        } catch (RuntimeException e) {
            mode = 0;
            ping = 0;
        }
        return new NmsHost.Player(uuid, p.getName(), p.getEntityId(), ((VWorld) at.getWorld()).dimensionKey(), at.getX(),
                at.getY(), at.getZ(), at.getYaw(), at.getPitch(), mode, ping, null, null);
    }

    @Override
    public List<UUID> onlinePlayers() {
        return List.copyOf(Layer.server.players.keySet());
    }

    private static VWorld world(String dimension) {
        for (org.bukkit.World w : Layer.server.getWorlds()) {
            if (((VWorld) w).dimensionKey().equals(dimension)) {
                return (VWorld) w;
            }
        }
        throw new IllegalArgumentException("no world " + dimension);
    }

    @Override
    public int blockState(String dimension, int x, int y, int z) {
        try {
            return ((VBlock) world(dimension).getBlockAt(x, y, z)).stateId();
        } catch (IllegalStateException e) {
            return -1;
        }
    }

    @Override
    public void setBlockState(String dimension, int x, int y, int z, int state) {
        ((VBlock) world(dimension).getBlockAt(x, y, z)).setBlockData(VBlockData.of(state), true);
    }

    @Override
    public long[] time(String dimension) {
        VWorld w = world(dimension);
        return new long[] {w.getFullTime(), w.getFullTime()};
    }

    @Override
    public int tickCount() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(Abi.ServerStats.SIZE);
        out.set(JAVA_INT, Abi.ServerStats.size, (int) Abi.ServerStats.SIZE);
        if (Host.server_stats(Native.plugin, out) != Abi.status.OK) {
            return 0;
        }
        return (int) out.get(JAVA_LONG, Abi.ServerStats.tick);
    }

    @Override
    public int maxPlayers() {
        return Layer.server.getMaxPlayers();
    }

    @Override
    public List<String> registryEntries(String registry) {
        var s = Native.scratch();
        if (Host.registry_entries(Native.plugin, s.str(registry), Native.sink(s)) != Abi.status.OK) {
            return null;
        }
        String text = Native.sunk();
        return text.isEmpty() ? List.of() : Arrays.asList(text.split("\n"));
    }

    @Override
    public String blockStateName(int id) {
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(512);
        if (Host.block_state_name(Native.plugin, id, buf) != Abi.status.OK) {
            return null;
        }
        return Native.string(buf, true);
    }

    @Override
    public Object bukkitEntity(Object entity) {
        UUID uuid = ((net.minecraft.world.entity.Entity) entity).getUUID();
        VPlayer p = Layer.server.players.get(uuid);
        return p != null ? p : Layer.server.getEntity(uuid);
    }

    @Override
    public Object bukkitWorld(String dimension) {
        return world(dimension);
    }

    @Override
    public Object bukkitServer() {
        return Layer.server;
    }
}
