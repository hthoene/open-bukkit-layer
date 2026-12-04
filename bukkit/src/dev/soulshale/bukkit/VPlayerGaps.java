// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.TileState;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.map.MapView;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Player methods of #588 that only talk to the player's client: fake effect and block entity
 * updates, a map sent at once, cookies asked from the client, and a data slot of the open
 * menu ({@code setWindowProperty}).
 */
public interface VPlayerGaps extends Player {
    // ----- Packets to this client only

    /** {@code update_mob_effect} of an entity, seen only by this player (Vanilla's flags: ambient, particles, icon). */
    @Override
    default void sendPotionEffectChange(LivingEntity entity, PotionEffect effect) {
        Objects.requireNonNull(entity, "Entity cannot be null");
        Objects.requireNonNull(effect, "Effect cannot be null");
        int id = VMenuViews.registryId("minecraft:mob_effect", effect.getType().getKey());
        if (id < 0) {
            throw new IllegalArgumentException("Unknown effect " + effect.getType().getKey());
        }
        int flags = (effect.isAmbient() ? 1 : 0) | (effect.hasParticles() ? 2 : 0) | (effect.hasIcon() ? 4 : 0);
        ClientPackets.send(getUniqueId(), ClientPackets.of("minecraft:update_mob_effect", new ClientPackets.Buf()
                .varInt(entity.getEntityId()).varInt(id).varInt(effect.getAmplifier()).varInt(effect.getDuration()).u8(flags)));
    }

    @Override
    default void sendPotionEffectChangeRemove(LivingEntity entity, PotionEffectType type) {
        Objects.requireNonNull(entity, "Entity cannot be null");
        Objects.requireNonNull(type, "Type cannot be null");
        int id = VMenuViews.registryId("minecraft:mob_effect", type.getKey());
        if (id < 0) {
            throw new IllegalArgumentException("Unknown effect " + type.getKey());
        }
        ClientPackets.send(getUniqueId(), ClientPackets.of("minecraft:remove_mob_effect",
                new ClientPackets.Buf().varInt(entity.getEntityId()).varInt(id)));
    }

    /** {@code block_entity_data} with the tile state's data at the location, seen only by this player. */
    @Override
    default void sendBlockUpdate(Location location, TileState tileState) {
        Objects.requireNonNull(location, "Location cannot be null");
        Objects.requireNonNull(tileState, "TileState cannot be null");
        if (!(tileState instanceof VTileState t)) {
            throw new IllegalArgumentException("Not a Soulshale tile state: " + tileState);
        }
        Map<String, Object> data = new java.util.LinkedHashMap<>(t.nbt());
        Object type = data.remove("id");
        int typeId = type instanceof String s ? VMenuViews.registryId("minecraft:block_entity_type", NamespacedKey.fromString(s)) : -1;
        if (typeId < 0) {
            throw new IllegalArgumentException("A tile state without a block entity type: " + tileState);
        }
        data.remove("x");
        data.remove("y");
        data.remove("z");
        byte[] named = BinaryNbt.write(data);
        ClientPackets.Buf b = new ClientPackets.Buf().i64(blockPos(location)).varInt(typeId);
        // Network NBT: the root's type byte without its name.
        b.u8(named[0]);
        b.out.write(named, 3, named.length - 3);
        ClientPackets.send(getUniqueId(), ClientPackets.of("minecraft:block_entity_data", b));
    }

    private static long blockPos(Location l) {
        return ((long) (l.getBlockX() & 0x3FFFFFF) << 38) | ((long) (l.getBlockZ() & 0x3FFFFFF) << 12) | (l.getBlockY() & 0xFFF);
    }

    @Override
    default void sendMap(MapView map) {
        Objects.requireNonNull(map, "Map cannot be null");
        if (!(map instanceof VMapView v)) {
            throw new IllegalArgumentException("Not a Soulshale map: " + map);
        }
        v.sendTo(this);
    }

    // ----- Cookies

    /**
     * Asks the client for its cookie under {@code key}; completes with its bytes, or null when it
     * has none (as Paper's). The answer is taken from the server's packets, never handled there.
     */
    @Override
    default CompletableFuture<byte[]> retrieveCookie(NamespacedKey key) {
        Objects.requireNonNull(key, "Cookie key cannot be null");
        CompletableFuture<byte[]> future = new CompletableFuture<>();
        Cookies.listen();
        Cookies.PENDING.computeIfAbsent(getUniqueId(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(key.toString(), k -> new ConcurrentLinkedQueue<>()).add(future);
        if (!ClientPackets.send(getUniqueId(), ClientPackets.of("minecraft:cookie_request", new ClientPackets.Buf().string(key.toString())))) {
            Cookies.PENDING.getOrDefault(getUniqueId(), Map.of()).getOrDefault(key.toString(), new ConcurrentLinkedQueue<>()).remove(future);
            future.completeExceptionally(new IllegalStateException("Player is not online"));
        }
        return future;
    }

    /** The cookie requests waiting for their answer, by player and key. */
    final class Cookies {
        private Cookies() {}

        static final Map<UUID, Map<String, Queue<CompletableFuture<byte[]>>>> PENDING = new ConcurrentHashMap<>();
        private static volatile boolean listening;
        /** Vanilla's longest cookie payload. */
        private static final int MAX_PAYLOAD = 5120;

        static synchronized void listen() {
            if (listening) {
                return;
            }
            listening = true;
            ServerPackets.listen(dev.soulshale.jvm.abi.SsNetwork.packet_state.PLAY, dev.soulshale.jvm.abi.SsNetwork.packet_direction.SERVERBOUND,
                    "minecraft:cookie_response", Cookies::answer);
        }

        /** {@code cookie_response}: the key, then the payload when the client has one. */
        private static byte[] answer(long connection, UUID player, String address, byte[] body) {
            ServerPackets.Reader r = new ServerPackets.Reader(body);
            r.varInt();
            String key = r.string(32767);
            byte[] payload = null;
            if (r.u8() != 0) {
                int len = r.varInt();
                if (len < 0 || len > MAX_PAYLOAD || r.at + len > body.length) {
                    return null;
                }
                payload = java.util.Arrays.copyOfRange(body, r.at, r.at + len);
            }
            Map<String, Queue<CompletableFuture<byte[]>>> byKey = PENDING.get(player);
            Queue<CompletableFuture<byte[]>> waiting = byKey == null ? null : byKey.get(key);
            CompletableFuture<byte[]> f = waiting == null ? null : waiting.poll();
            if (f == null) {
                // Not asked by a plugin: the server's own handling (it never asks).
                return null;
            }
            f.complete(payload);
            return ServerPackets.CANCEL;
        }
    }

    // ----- The open menu

    /** A data slot of the open menu (furnace progress, enchantment costs, ...) when the menu is of the property's type. */
    @Override
    default boolean setWindowProperty(InventoryView.Property prop, int value) {
        Objects.requireNonNull(prop, "Property cannot be null");
        InventoryView view = getOpenInventory();
        if (view.getType() != prop.getType()) {
            return false;
        }
        VMenuViews.setData((VPlayer) this, prop.getId(), value);
        return true;
    }
}
