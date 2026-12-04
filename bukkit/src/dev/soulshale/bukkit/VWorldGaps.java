// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.lang.ref.Cleaner;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Fluid;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

/**
 * World methods of #588 on top of {@link VWorld} (which implements this interface): entities
 * created outside the world and added later ({@code createEntity}, {@code addEntity},
 * {@code Entity.spawnAt}), fluid data, the two-dimensional biome setter and the players that see
 * a chunk.
 */
interface VWorldGaps extends World {
    private VWorld self() {
        return (VWorld) this;
    }

    // ----- Entities outside the world

    @Override
    default <T extends Entity> T createEntity(Location location, Class<T> clazz) {
        VEntityKinds.notNull(location, "Location");
        VEntityKinds.notNull(clazz, "Entity class");
        EntityType type = VWorld.typeOf(clazz);
        if (type == null || !type.isSpawnable() || type == EntityType.PLAYER) {
            throw new IllegalArgumentException("Cannot create an entity for " + clazz.getName());
        }
        return clazz.cast(Unspawned.create(self(), type, location, Map.of()));
    }

    @Override
    default <T extends Entity> T addEntity(T entity) {
        VEntityKinds.notNull(entity, "Entity");
        if (!Unspawned.isUnspawned(entity)) {
            throw new IllegalArgumentException("Entity has already been added to a world");
        }
        @SuppressWarnings("unchecked")
        T added = (T) Unspawned.spawn(entity, null, this);
        if (added == null) {
            throw new IllegalArgumentException("Could not add " + entity.getType() + " to the world");
        }
        return added;
    }

    /**
     * Entities a plugin created that are in no world yet: their data lives in the layer (as for
     * {@link VEntityKinds#DETACHED}) until they are spawned; an entity object the plugin drops
     * takes its data with it.
     */
    final class Unspawned {
        private Unspawned() {}

        private static final Cleaner CLEANER = Cleaner.create();
        private static final Map<UUID, EntityType> TYPES = new java.util.concurrent.ConcurrentHashMap<>();

        /** A new entity of {@code type} at {@code at} with {@code data} (its summon data). */
        static Entity create(VWorld world, EntityType type, Location at, Map<String, Object> data) {
            UUID id = UUID.randomUUID();
            Map<String, Object> nbt = new LinkedHashMap<>(data);
            nbt.put("Pos", List.of(at.getX(), at.getY(), at.getZ()));
            nbt.putIfAbsent("Rotation", List.of(at.getYaw(), at.getPitch()));
            VEntityKinds.DETACHED.put(id, nbt);
            TYPES.put(id, type);
            Entity e = VEntity.create(world, id, type);
            CLEANER.register(e, () -> {
                VEntityKinds.DETACHED.remove(id);
                TYPES.remove(id);
            });
            return e;
        }

        static boolean isUnspawned(Entity e) {
            return !TYPES.isEmpty() && TYPES.containsKey(e.getUniqueId());
        }

        /**
         * Adds the entity to {@code world} at {@code at} (its own position without one), keeping
         * its UUID; the entity as it is in the world, null when it was not added.
         */
        static Entity spawn(Entity e, Location at, World world) {
            UUID id = e.getUniqueId();
            EntityType type = TYPES.remove(id);
            Map<String, Object> nbt = VEntityKinds.DETACHED.remove(id);
            if (type == null || nbt == null) {
                return null;
            }
            Map<String, Object> data = new LinkedHashMap<>(nbt);
            List<?> pos = data.remove("Pos") instanceof List<?> l ? l : List.of(0.0, 0.0, 0.0);
            if (at != null) {
                data.put("Rotation", List.of(at.getYaw(), at.getPitch()));
            }
            data.put("UUID", VEntityKinds.uuidNbt(id));
            double x = at != null ? at.getX() : ((Number) pos.get(0)).doubleValue();
            double y = at != null ? at.getY() : ((Number) pos.get(1)).doubleValue();
            double z = at != null ? at.getZ() : ((Number) pos.get(2)).doubleValue();
            Entity spawned = NativeAccess.spawn(world, type.getKey().toString(), x, y, z, Snbt.write(data));
            if (spawned == null) {
                return null;
            }
            if (e instanceof VEntity v && spawned.getUniqueId().equals(id)) {
                v.world = (VWorld) world;
                return e;
            }
            return VEntity.create((VWorld) world, spawned.getUniqueId(), type);
        }
    }

    // ----- Fluids

    @Override
    default io.papermc.paper.block.fluid.FluidData getFluidData(int x, int y, int z) {
        return fluid(getBlockData(x, y, z));
    }

    /**
     * {@code BlockState.getFluidState}: a liquid by its level (0 a source, 1 to 7 flowing with
     * 8 - level, 8 and up falling with 8), waterlogged blocks and bubble columns a water source.
     */
    static io.papermc.paper.block.fluid.FluidData fluid(BlockData data) {
        String id = data.getMaterial().getKey().toString();
        if (id.equals("minecraft:water") || id.equals("minecraft:lava")) {
            boolean water = id.equals("minecraft:water");
            int level = data instanceof Levelled l ? l.getLevel() : 0;
            if (level == 0) {
                return new Fluids(water ? Fluid.WATER : Fluid.LAVA, 8, false);
            }
            Fluid flowing = water ? Fluid.FLOWING_WATER : Fluid.FLOWING_LAVA;
            return level >= 8 ? new Fluids(flowing, 8, true) : new Fluids(flowing, 8 - level, false);
        }
        if (data instanceof Waterlogged w && w.isWaterlogged() || id.equals("minecraft:bubble_column")) {
            return new Fluids(Fluid.WATER, 8, false);
        }
        return new Fluids(Fluid.EMPTY, 0, false);
    }

    /** A fluid state: its fluid, amount (1 to 8) and whether it falls. */
    record Fluids(Fluid fluid, int amount, boolean falling) implements io.papermc.paper.block.fluid.FluidData {
        @Override
        public Fluid getFluidType() {
            return fluid;
        }

        @Override
        public io.papermc.paper.block.fluid.FluidData clone() {
            return this;
        }

        @Override
        public int getLevel() {
            return amount;
        }

        @Override
        public boolean isSource() {
            return fluid == Fluid.WATER || fluid == Fluid.LAVA;
        }

        private boolean water() {
            return fluid == Fluid.WATER || fluid == Fluid.FLOWING_WATER;
        }

        private boolean same(Fluids other) {
            return fluid != Fluid.EMPTY && other.fluid != Fluid.EMPTY && water() == other.water();
        }

        private float ownHeight() {
            return amount / 9.0f;
        }

        private static Fluids at(org.bukkit.block.Block b) {
            return (Fluids) VWorldGaps.fluid(b.getBlockData());
        }

        /** {@code FluidState.getHeight}: a full block under the same fluid, else its own height. */
        @Override
        public float computeHeight(Location location) {
            if (fluid == Fluid.EMPTY) {
                return 0;
            }
            return same(at(location.getBlock().getRelative(org.bukkit.block.BlockFace.UP))) ? 1.0f : ownHeight();
        }

        /** {@code FlowingFluid.getFlow}: toward lower neighbours, downward along walls while falling. */
        @Override
        public org.bukkit.util.Vector computeFlowDirection(Location location) {
            if (fluid == Fluid.EMPTY) {
                return new org.bukkit.util.Vector();
            }
            org.bukkit.block.Block block = location.getBlock();
            double x = 0;
            double z = 0;
            for (org.bukkit.block.BlockFace face : HORIZONTAL) {
                org.bukkit.block.Block side = block.getRelative(face);
                Fluids n = at(side);
                if (n.fluid != Fluid.EMPTY && !same(n)) {
                    continue;
                }
                float h = n.ownHeight();
                float diff = 0;
                if (h == 0) {
                    if (!side.getType().isSolid()) {
                        Fluids below = at(side.getRelative(org.bukkit.block.BlockFace.DOWN));
                        if ((below.fluid == Fluid.EMPTY || same(below)) && below.ownHeight() > 0) {
                            diff = ownHeight() - (below.ownHeight() - 0.8888889f);
                        }
                    }
                } else {
                    diff = ownHeight() - h;
                }
                x += face.getModX() * diff;
                z += face.getModZ() * diff;
            }
            org.bukkit.util.Vector flow = new org.bukkit.util.Vector(x, 0, z);
            if (falling) {
                for (org.bukkit.block.BlockFace face : HORIZONTAL) {
                    if (solidFace(block.getRelative(face), face) || solidFace(block.getRelative(org.bukkit.block.BlockFace.UP).getRelative(face), face)) {
                        flow = normalize(flow).add(new org.bukkit.util.Vector(0, -6, 0));
                        break;
                    }
                }
            }
            return normalize(flow);
        }

        private boolean solidFace(org.bukkit.block.Block b, org.bukkit.block.BlockFace face) {
            if (same(at(b))) {
                return false;
            }
            return b.getBlockData().isFaceSturdy(face.getOppositeFace(), org.bukkit.block.BlockSupport.FULL);
        }

        private static org.bukkit.util.Vector normalize(org.bukkit.util.Vector v) {
            double len = v.length();
            return len < 1.0E-5 ? new org.bukkit.util.Vector() : v.multiply(1 / len);
        }

        private static final org.bukkit.block.BlockFace[] HORIZONTAL = {org.bukkit.block.BlockFace.NORTH,
                org.bukkit.block.BlockFace.SOUTH, org.bukkit.block.BlockFace.WEST, org.bukkit.block.BlockFace.EAST};
    }

    // ----- Biomes and chunk viewers

    /** The biome of the whole column, as Bukkit's two-dimensional setter. */
    @Override
    @SuppressWarnings("deprecation")
    default void setBiome(int x, int z, org.bukkit.block.Biome biome) {
        VEntityKinds.notNull(biome, "Biome");
        NativeAccess.setBiome(self(), x, getMinHeight(), z, x, getMaxHeight() - 1, z, biome.getKey().toString());
    }

    /**
     * The players whose view holds the chunk: Vanilla's {@code ChunkTrackingView} of their chunk
     * with the distance the server sends them (their client's, at most the world's).
     */
    @Override
    default Collection<Player> getPlayersSeeingChunk(int x, int z) {
        List<Player> seeing = new ArrayList<>();
        int world = getViewDistance();
        for (Player p : getPlayers()) {
            Location l = p.getLocation();
            int distance = Math.clamp(p.getClientViewDistance(), 2, Math.max(2, world));
            long dx = Math.max(0, Math.abs(x - (l.getBlockX() >> 4)) - 2L);
            long dz = Math.max(0, Math.abs(z - (l.getBlockZ() >> 4)) - 2L);
            if (dx * dx + dz * dz < (long) distance * distance) {
                seeing.add(p);
            }
        }
        return seeing;
    }

    @Override
    default Collection<Player> getPlayersSeeingChunk(org.bukkit.Chunk chunk) {
        return getPlayersSeeingChunk(chunk.getX(), chunk.getZ());
    }
}
