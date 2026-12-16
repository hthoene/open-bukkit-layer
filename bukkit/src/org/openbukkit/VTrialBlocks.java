// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.gson.JsonElement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootTable;
import org.bukkit.util.BoundingBox;

/**
 * Block states of the trial chamber blocks and the conduit, each over its block entity's data as
 * Vanilla saves it: vaults ({@code config}, {@code server_data}, {@code shared_data}), trial
 * spawners with their normal and ominous configurations, and conduits (the target; the frame is
 * read from the world).
 */
final class VTrialBlocks {
    private VTrialBlocks() {}

    /** A UUID as Vanilla's int array. */
    static int[] uuidNbt(UUID id) {
        long m = id.getMostSignificantBits();
        long l = id.getLeastSignificantBits();
        return new int[] {(int) (m >> 32), (int) m, (int) (l >> 32), (int) l};
    }

    /** A UUID of Vanilla's int array, null for another value. */
    static UUID uuidOf(Object o) {
        if (o instanceof int[] a && a.length == 4) {
            return new UUID((long) a[0] << 32 | (a[1] & 0xffffffffL), (long) a[2] << 32 | (a[3] & 0xffffffffL));
        }
        return null;
    }

    /** The UUIDs of an NBT list, in order, without repeats. */
    static Set<UUID> uuids(Object list) {
        Set<UUID> out = new LinkedHashSet<>();
        for (Object o : VTileState.list(list)) {
            UUID u = uuidOf(o);
            if (u != null) {
                out.add(u);
            }
        }
        return out;
    }

    /** UUIDs as an NBT list. */
    static List<Object> uuidList(Collection<UUID> ids) {
        List<Object> out = new ArrayList<>();
        ids.forEach(u -> out.add(uuidNbt(u)));
        return out;
    }

    /** A loot table by its key, as the server has it. */
    static LootTable lootTable(Object key) {
        NamespacedKey k = key instanceof String s ? NamespacedKey.fromString(s) : null;
        return k == null ? null : new VLootTable(k);
    }

    /** A data pack JSON value as NBT: objects and arrays as maps and lists, whole numbers as int or long. */
    static Object nbtOf(JsonElement e) {
        if (e.isJsonObject()) {
            Map<String, Object> m = new LinkedHashMap<>();
            e.getAsJsonObject().entrySet().forEach(x -> m.put(x.getKey(), nbtOf(x.getValue())));
            return m;
        }
        if (e.isJsonArray()) {
            List<Object> l = new ArrayList<>();
            e.getAsJsonArray().forEach(x -> l.add(nbtOf(x)));
            return l;
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isBoolean()) {
            return e.getAsBoolean();
        }
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            String text = e.getAsString();
            if (text.indexOf('.') >= 0 || text.indexOf('e') >= 0 || text.indexOf('E') >= 0) {
                return e.getAsDouble();
            }
            long v = e.getAsLong();
            return v == (int) v ? (Object) (int) v : (Object) v;
        }
        return e.isJsonNull() ? "" : e.getAsString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> compound(Object compound) {
        return compound instanceof Map<?, ?> m ? new LinkedHashMap<>((Map<String, Object>) m) : new LinkedHashMap<>();
    }

    // ----- Vault

    /** A vault: its config, the players it rewarded and the item it shows. */
    public abstract static class VVault extends VTileState implements org.bukkit.block.Vault {
        static final String DEFAULT_LOOT = "minecraft:chests/trial_chambers/reward";

        protected VVault(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        private Map<String, Object> part(String key) {
            return compound(get(key));
        }

        /** The config; a vault without one has Vanilla's default config (with the trial key). */
        private Map<String, Object> config() {
            if (get("config") instanceof Map<?, ?>) {
                return part("config");
            }
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("loot_table", DEFAULT_LOOT);
            c.put("activation_range", 4.0);
            c.put("deactivation_range", 4.5);
            c.put("key_item", Snbt.compound("{id:\"minecraft:trial_key\",count:1}"));
            return c;
        }

        private double range(String key, double fallback) {
            return config().get(key) instanceof Number n ? n.doubleValue() : fallback;
        }

        @Override
        public double getActivationRange() {
            return range("activation_range", 4.0);
        }

        @Override
        public void setActivationRange(double range) {
            if (!Double.isFinite(range) || range > getDeactivationRange()) {
                throw new IllegalArgumentException(
                        "activation range must be a number not above the deactivation range");
            }
            Map<String, Object> c = config();
            c.put("activation_range", range);
            put("config", c);
        }

        @Override
        public double getDeactivationRange() {
            return range("deactivation_range", 4.5);
        }

        @Override
        public void setDeactivationRange(double range) {
            if (!Double.isFinite(range) || range < getActivationRange()) {
                throw new IllegalArgumentException(
                        "deactivation range must be a number not below the activation range");
            }
            Map<String, Object> c = config();
            c.put("deactivation_range", range);
            put("config", c);
        }

        @Override
        public ItemStack getKeyItem() {
            Object key = config().get("key_item");
            if (key instanceof Map<?, ?> m && !m.isEmpty()) {
                VItemStack s = VItemStack.fromSnbt(Snbt.write(m));
                if (!s.isEmpty()) {
                    return s;
                }
            }
            return ItemStack.empty();
        }

        @Override
        public void setKeyItem(ItemStack key) {
            Map<String, Object> c = config();
            c.put("key_item", itemNbt(key));
            put("config", c);
        }

        @Override
        public LootTable getLootTable() {
            Object t = config().get("loot_table");
            return lootTable(t instanceof String ? t : DEFAULT_LOOT);
        }

        @Override
        public void setLootTable(LootTable table) {
            Map<String, Object> c = config();
            c.put("loot_table", Objects.requireNonNull(table, "table").getKey().toString());
            put("config", c);
        }

        @Override
        public LootTable getDisplayedLootTable() {
            Object t = config().get("override_loot_table_to_display");
            return t instanceof String ? lootTable(t) : null;
        }

        @Override
        public void setDisplayedLootTable(LootTable table) {
            Map<String, Object> c = config();
            if (table == null) {
                if (c.containsKey("override_loot_table_to_display") && isPlaced()) {
                    // A merge into the block entity only adds and replaces keys.
                    throw new UnsupportedOperationException(
                            "Open Bukkit Layer: clearing a vault's displayed loot table is not implemented yet");
                }
                c.remove("override_loot_table_to_display");
            } else {
                c.put("override_loot_table_to_display", table.getKey().toString());
            }
            put("config", c);
        }

        @Override
        public long getNextStateUpdateTime() {
            return part("server_data").get("state_updating_resumes_at") instanceof Number n ? n.longValue() : 0;
        }

        @Override
        public void setNextStateUpdateTime(long time) {
            Map<String, Object> s = part("server_data");
            s.put("state_updating_resumes_at", time);
            put("server_data", s);
        }

        private Set<UUID> rewarded() {
            return uuids(part("server_data").get("rewarded_players"));
        }

        private void rewarded(Set<UUID> players) {
            Map<String, Object> s = part("server_data");
            s.put("rewarded_players", uuidList(players));
            put("server_data", s);
        }

        @Override
        public Collection<UUID> getRewardedPlayers() {
            return Collections.unmodifiableSet(rewarded());
        }

        @Override
        public boolean addRewardedPlayer(UUID player) {
            Set<UUID> r = rewarded();
            if (!r.add(Objects.requireNonNull(player, "player"))) {
                return false;
            }
            // Vanilla keeps at most 128 rewarded players and drops the oldest first.
            while (r.size() > 128) {
                r.remove(r.iterator().next());
            }
            rewarded(r);
            return true;
        }

        @Override
        public boolean removeRewardedPlayer(UUID player) {
            Set<UUID> r = rewarded();
            if (!r.remove(player)) {
                return false;
            }
            rewarded(r);
            return true;
        }

        @Override
        public boolean hasRewardedPlayer(UUID player) {
            return rewarded().contains(player);
        }

        @Override
        public Set<UUID> getConnectedPlayers() {
            return Collections.unmodifiableSet(uuids(part("shared_data").get("connected_players")));
        }

        @Override
        public boolean hasConnectedPlayer(UUID player) {
            return getConnectedPlayers().contains(player);
        }

        @Override
        public ItemStack getDisplayedItem() {
            Object item = part("shared_data").get("display_item");
            if (item instanceof Map<?, ?> m && !m.isEmpty()) {
                VItemStack s = VItemStack.fromSnbt(Snbt.write(m));
                if (!s.isEmpty()) {
                    return s;
                }
            }
            return ItemStack.empty();
        }

        @Override
        public void setDisplayedItem(ItemStack item) {
            Map<String, Object> s = part("shared_data");
            s.put("display_item", itemNbt(item));
            put("shared_data", s);
        }
    }

    // ----- Trial spawner

    /** A trial spawner: its timing, the players and mobs it tracks and its two configurations. */
    public abstract static class VTrialSpawner extends VTileState implements org.bukkit.block.TrialSpawner {
        protected VTrialSpawner(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        private long getLong(String key) {
            return get(key) instanceof Number n ? n.longValue() : 0;
        }

        @Override
        public long getCooldownEnd() {
            return getLong("cooldown_ends_at");
        }

        @Override
        public void setCooldownEnd(long ticks) {
            put("cooldown_ends_at", ticks);
        }

        @Override
        public long getNextSpawnAttempt() {
            return getLong("next_mob_spawns_at");
        }

        @Override
        public void setNextSpawnAttempt(long ticks) {
            put("next_mob_spawns_at", ticks);
        }

        @Override
        public int getCooldownLength() {
            return getInt("target_cooldown_length", 36000);
        }

        @Override
        public void setCooldownLength(int ticks) {
            put("target_cooldown_length", ticks);
        }

        @Override
        public int getRequiredPlayerRange() {
            return getInt("required_player_range", 14);
        }

        @Override
        public void setRequiredPlayerRange(int range) {
            put("required_player_range", range);
        }

        private Set<UUID> tracked(String key) {
            return uuids(get(key));
        }

        private void track(String key, UUID id, boolean on) {
            Set<UUID> ids = tracked(key);
            if (on ? ids.add(id) : ids.remove(id)) {
                put(key, uuidList(ids));
            }
        }

        @Override
        public Collection<Player> getTrackedPlayers() {
            List<Player> out = new ArrayList<>();
            for (UUID u : tracked("registered_players")) {
                Player p = Bukkit.getPlayer(u);
                if (p != null) {
                    out.add(p);
                }
            }
            return Collections.unmodifiableList(out);
        }

        @Override
        public boolean isTrackingPlayer(Player player) {
            return tracked("registered_players").contains(player.getUniqueId());
        }

        @Override
        public void startTrackingPlayer(Player player) {
            track("registered_players", player.getUniqueId(), true);
        }

        @Override
        public void stopTrackingPlayer(Player player) {
            track("registered_players", player.getUniqueId(), false);
        }

        @Override
        public Collection<Entity> getTrackedEntities() {
            List<Entity> out = new ArrayList<>();
            for (UUID u : tracked("current_mobs")) {
                Entity e = Bukkit.getEntity(u);
                if (e != null) {
                    out.add(e);
                }
            }
            return Collections.unmodifiableList(out);
        }

        @Override
        public boolean isTrackingEntity(Entity entity) {
            return tracked("current_mobs").contains(entity.getUniqueId());
        }

        @Override
        public void startTrackingEntity(Entity entity) {
            track("current_mobs", entity.getUniqueId(), true);
        }

        @Override
        public void stopTrackingEntity(Entity entity) {
            track("current_mobs", entity.getUniqueId(), false);
        }

        @Override
        public boolean isOminous() {
            return getBlockData() instanceof org.bukkit.block.data.type.TrialSpawner t && t.isOminous();
        }

        @Override
        public void setOminous(boolean ominous) {
            if (getBlockData() instanceof org.bukkit.block.data.type.TrialSpawner t) {
                t.setOminous(ominous);
                setBlockData(t);
            }
        }

        @Override
        public org.bukkit.spawner.TrialSpawnerConfiguration getNormalConfiguration() {
            return VTrialConfig.of(this, "normal_config");
        }

        @Override
        public org.bukkit.spawner.TrialSpawnerConfiguration getOminousConfiguration() {
            return VTrialConfig.of(this, "ominous_config");
        }

        /** A configuration as its compound: an inline one as it is, one of the registry as its entry. */
        Map<String, Object> config(String key) {
            Object v = get(key);
            if (v instanceof String id) {
                String full = id.contains(":") ? id : "minecraft:" + id;
                return compound(nbtOf(VWorld.registryEntry("minecraft:trial_spawner", full)));
            }
            return compound(v);
        }
    }

    /**
     * One configuration of a trial spawner; a change makes it inline (a copy of the registry's
     * entry with the change), like Vanilla's spawner data that holds an inline configuration.
     */
    public abstract static class VTrialConfig implements org.bukkit.spawner.TrialSpawnerConfiguration, VSpawnerData {
        @Override
        public Object spawnTag(String tag) {
            Object entries = config().get("spawn_potentials");
            if (tag.equals("SpawnPotentials")) return entries;
            var list = VTileState.list(entries);
            return !list.isEmpty() && list.getFirst() instanceof Map<?, ?> first ? first.get("data") : null;
        }

        @Override
        public void spawnTag(String tag, Object value) {
            if (!tag.equals("SpawnPotentials")) throw new IllegalArgumentException(tag);
            set("spawn_potentials", value);
        }

        private static final java.lang.invoke.MethodHandle NEW =
                Impl.constructor(VTrialConfig.class, VTrialSpawner.class, String.class);

        final VTrialSpawner spawner;
        final String key;

        protected VTrialConfig(VTrialSpawner spawner, String key) {
            this.spawner = spawner;
            this.key = key;
        }

        static VTrialConfig of(VTrialSpawner spawner, String key) {
            try {
                return (VTrialConfig) NEW.invokeExact(spawner, key);
            } catch (Throwable t) {
                throw org.openbukkit.jvm.Native.rethrow(t);
            }
        }

        private Map<String, Object> config() {
            return spawner.config(key);
        }

        private float number(String name, float fallback) {
            return config().get(name) instanceof Number n ? n.floatValue() : fallback;
        }

        private void set(String name, Object value) {
            Map<String, Object> c = config();
            c.put(name, value);
            spawner.put(key, c);
        }

        @Override
        public float getBaseSpawnsBeforeCooldown() {
            return number("total_mobs", 6);
        }

        @Override
        public void setBaseSpawnsBeforeCooldown(float amount) {
            set("total_mobs", amount);
        }

        @Override
        public float getBaseSimultaneousEntities() {
            return number("simultaneous_mobs", 2);
        }

        @Override
        public void setBaseSimultaneousEntities(float amount) {
            set("simultaneous_mobs", amount);
        }

        @Override
        public float getAdditionalSpawnsBeforeCooldown() {
            return number("total_mobs_added_per_player", 2);
        }

        @Override
        public void setAdditionalSpawnsBeforeCooldown(float amount) {
            set("total_mobs_added_per_player", amount);
        }

        @Override
        public float getAdditionalSimultaneousEntities() {
            return number("simultaneous_mobs_added_per_player", 1);
        }

        @Override
        public void setAdditionalSimultaneousEntities(float amount) {
            set("simultaneous_mobs_added_per_player", amount);
        }

        @Override
        public int getDelay() {
            return (int) number("ticks_between_spawn", 40);
        }

        @Override
        public void setDelay(int delay) {
            set("ticks_between_spawn", delay);
        }

        @Override
        public int getSpawnRange() {
            return (int) number("spawn_range", 4);
        }

        @Override
        public void setSpawnRange(int range) {
            set("spawn_range", range);
        }

        @Override
        public int getRequiredPlayerRange() {
            return spawner.getRequiredPlayerRange();
        }

        @Override
        public void setRequiredPlayerRange(int range) {
            spawner.setRequiredPlayerRange(range);
        }

        @Override
        public EntityType getSpawnedType() {
            // The first potential spawn: Vanilla picks among them by weight.
            for (Object o : VTileState.list(config().get("spawn_potentials"))) {
                if (o instanceof Map<?, ?> e
                        && e.get("data") instanceof Map<?, ?> d
                        && d.get("entity") instanceof Map<?, ?> en
                        && en.get("id") instanceof String id
                        && NamespacedKey.fromString(id) != null) {
                    return Registry.ENTITY_TYPE.get(NamespacedKey.fromString(id));
                }
            }
            return null;
        }

        @Override
        public void setSpawnedType(EntityType type) {
            if (type != null && (!type.isSpawnable() || type == EntityType.UNKNOWN)) {
                throw new IllegalArgumentException("Can't spawn EntityType " + type + " from trial spawners!");
            }
            List<Object> potentials = new ArrayList<>();
            if (type != null) {
                Map<String, Object> entity =
                        new LinkedHashMap<>(Map.of("id", type.getKey().toString()));
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("data", new LinkedHashMap<>(Map.of("entity", entity)));
                entry.put("weight", 1);
                potentials.add(entry);
            }
            set("spawn_potentials", potentials);
        }

        /** The weighted reward tables as their compounds. */
        private Map<String, Integer> rewards() {
            Map<String, Integer> out = new LinkedHashMap<>();
            Object list = config().get("loot_tables_to_eject");
            if (list == null) {
                out.put("minecraft:spawners/trial_chamber/consumables", 1);
                out.put("minecraft:spawners/trial_chamber/key", 1);
                return out;
            }
            for (Object o : VTileState.list(list)) {
                if (o instanceof Map<?, ?> e && e.get("data") instanceof String id) {
                    out.put(
                            id.contains(":") ? id : "minecraft:" + id,
                            e.get("weight") instanceof Number n ? n.intValue() : 1);
                }
            }
            return out;
        }

        private void rewards(Map<String, Integer> rewards) {
            List<Object> list = new ArrayList<>();
            rewards.forEach((id, w) -> {
                Map<String, Object> e = new LinkedHashMap<>();
                e.put("data", id);
                e.put("weight", w);
                list.add(e);
            });
            set("loot_tables_to_eject", list);
        }

        @Override
        public Map<LootTable, Integer> getPossibleRewards() {
            Map<LootTable, Integer> out = new LinkedHashMap<>();
            rewards().forEach((id, w) -> {
                LootTable t = lootTable(id);
                if (t != null) {
                    out.put(t, w);
                }
            });
            return out;
        }

        @Override
        public void addPossibleReward(LootTable table, int weight) {
            if (weight < 1) {
                throw new IllegalArgumentException("Weight must be at least 1");
            }
            Map<String, Integer> r = rewards();
            r.put(Objects.requireNonNull(table, "table").getKey().toString(), weight);
            rewards(r);
        }

        @Override
        public void removePossibleReward(LootTable table) {
            Map<String, Integer> r = rewards();
            if (r.remove(table.getKey().toString()) != null) {
                rewards(r);
            }
        }

        @Override
        public void setPossibleRewards(Map<LootTable, Integer> rewards) {
            Map<String, Integer> r = new LinkedHashMap<>();
            if (rewards != null) {
                rewards.forEach((t, w) -> {
                    if (t == null || w == null || w < 1) {
                        throw new IllegalArgumentException("Loot tables must not be null and weights at least 1");
                    }
                    r.put(t.getKey().toString(), w);
                });
            }
            rewards(r);
        }
    }

    // ----- Conduit

    /** A conduit: its frame and water read from the world as Vanilla checks them, and its target. */
    public abstract static class VConduit extends VTileState implements org.bukkit.block.Conduit {
        private static final Set<Material> FRAME =
                Set.of(Material.PRISMARINE, Material.PRISMARINE_BRICKS, Material.SEA_LANTERN, Material.DARK_PRISMARINE);

        protected VConduit(VWorld world, int x, int y, int z, int state) {
            super(world, x, y, z, state);
        }

        /** Whether a block holds water: water, a bubble column, an underwater plant or a waterlogged block. */
        private static boolean water(Block b) {
            Material m = b.getType();
            return m == Material.WATER
                    || m == Material.BUBBLE_COLUMN
                    || m == Material.KELP
                    || m == Material.KELP_PLANT
                    || m == Material.SEAGRASS
                    || m == Material.TALL_SEAGRASS
                    || b.getBlockData() instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged();
        }

        /** Whether the 3x3x3 around the conduit (itself included) is all water. */
        private boolean surrounded() {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (!water(world.getBlockAt(x + dx, y + dy, z + dz))) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        /** The frame positions Vanilla checks: the three 5x5 rings through the conduit's axes. */
        private static boolean framePosition(int dx, int dy, int dz) {
            int ax = Math.abs(dx);
            int ay = Math.abs(dy);
            int az = Math.abs(dz);
            return (ax > 1 || ay > 1 || az > 1)
                    && (dx == 0 && (ay == 2 || az == 2)
                            || dy == 0 && (ax == 2 || az == 2)
                            || dz == 0 && (ax == 2 || ay == 2));
        }

        @Override
        public Collection<Block> getFrameBlocks() {
            List<Block> out = new ArrayList<>();
            if (world == null) {
                return out;
            }
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (framePosition(dx, dy, dz)) {
                            Block b = world.getBlockAt(x + dx, y + dy, z + dz);
                            if (FRAME.contains(b.getType())) {
                                out.add(b);
                            }
                        }
                    }
                }
            }
            return out;
        }

        @Override
        public int getFrameBlockCount() {
            return getFrameBlocks().size();
        }

        @Override
        public boolean isActive() {
            return world != null && surrounded() && getFrameBlockCount() >= 16;
        }

        @Override
        public boolean isHunting() {
            return world != null && surrounded() && getFrameBlockCount() >= 42;
        }

        @Override
        public int getRange() {
            return getFrameBlockCount() / 7 * 16;
        }

        @Override
        public BoundingBox getHuntingArea() {
            return new BoundingBox(x - 8, y - 8, z - 8, x + 9, y + 9, z + 9);
        }

        private UUID targetId() {
            return uuidOf(get("Target"));
        }

        @Override
        public LivingEntity getTarget() {
            UUID id = targetId();
            return id != null && Bukkit.getEntity(id) instanceof LivingEntity l ? l : null;
        }

        @Override
        public boolean hasTarget() {
            LivingEntity t = getTarget();
            return t != null && t.isValid() && !t.isDead();
        }

        @Override
        public boolean setTarget(LivingEntity target) {
            UUID id = target == null ? null : target.getUniqueId();
            if (Objects.equals(id, targetId())) {
                return false;
            }
            // An array that is no UUID is no target: Vanilla then looks for a new one.
            put("Target", id == null ? new int[0] : uuidNbt(id));
            return true;
        }
    }
}
