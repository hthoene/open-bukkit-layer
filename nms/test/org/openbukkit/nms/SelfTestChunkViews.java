// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import static org.openbukkit.nms.SelfTest.check;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import org.bukkit.Chunk;
import org.bukkit.entity.Player;

/** Edits of a chunk section and the players who have a chunk, without a server. */
final class SelfTestChunkViews {
    private SelfTestChunkViews() {}

    private static final int CX = 0;
    private static final int CZ = 0;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState CHEST = Blocks.CHEST.defaultBlockState();
    private static final BlockState SIGN = Blocks.OAK_SIGN.defaultBlockState();

    private static BlockPos at(int x, int y, int z) {
        return new BlockPos(CX * 16 + x, y, CZ * 16 + z);
    }

    /** A filled box holds the value and hands over exactly the entries that held another one. */
    static void boxes(ShadowLevel level, Host host) {
        host.running = true;
        int[][] boxes = {
            {4, 5, 4, 6, 7, 9}, {0, 0, 0, 15, 15, 15}, {15, 3, 0, 15, 9, 2}, {5, 6, 5, 5, 6, 5}, {3, 4, 9, 7, 6, 8}
        };
        boolean same = true;
        for (int[] b : boxes) {
            for (BlockState state : List.of(AIR, STONE)) {
                EditedContainer<BlockState> section = level.edits().states(CX, 4, CZ);
                BlockState[] expected = new BlockState[EditedContainer.SIZE];
                long[] changes = new long[EditedContainer.SIZE / 64];
                for (int i = 0; i < expected.length; i++) {
                    int x = i & 15;
                    int y = i >> 8;
                    int z = i >> 4 & 15;
                    expected[i] = section.get(x, y, z);
                    boolean inside = b[0] <= x && x <= b[3] && b[1] <= y && y <= b[4] && b[2] <= z && z <= b[5];
                    if (inside && expected[i] != state) {
                        expected[i] = state;
                        changes[i / 64] |= 1L << i % 64;
                    }
                }
                section.fillUnchecked(b[0], b[1], b[2], b[3], b[4], b[5], state);
                for (int i = 0; i < expected.length; i++) {
                    same &= section.get(i & 15, i >> 8, i >> 4 & 15) == expected[i];
                }
                long[] taken = section.takeChanged();
                same &= Arrays.equals(taken == null ? new long[changes.length] : taken, changes);
                host.next();
            }
        }
        host.running = false;
        check(same, "a filled box of a section and its changes");
    }

    /** The players who have a chunk, and of them those at the border of what they have. */
    static void viewers(SelfTest.FakeHost host, ServerPlayer player) {
        var map = player.level().getChunkSource().chunkMap;
        Set<Long> sent = new HashSet<>();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                sent.add(Chunk.getChunkKey(x, z));
            }
        }
        host.viewer = (Player) Proxy.newProxyInstance(
                Player.class.getClassLoader(),
                new Class<?>[] {Player.class},
                (proxy, method, args) -> method.getName().equals("getSentChunkKeys") ? sent : null);
        try {
            boolean right = true;
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    var pos = new ChunkPos(x, z);
                    int ring = Math.max(Math.abs(x), Math.abs(z));
                    right &= map.isChunkTracked(player, x, z) == ring <= 2
                            && map.getPlayers(pos, false).contains(player) == ring <= 2
                            && map.getPlayers(pos, true).contains(player) == (ring == 2);
                }
            }
            sent.remove(Chunk.getChunkKey(1, -1));
            right &= map.getPlayers(new ChunkPos(0, 0), true).contains(player);
            check(right, "the players who have a chunk, all and those at the border of their chunks");
        } finally {
            host.viewer = null;
        }
    }

    /** One chunk with two chests and a sign over a stone floor. */
    static final class Host implements ChunkHost {
        volatile boolean running;
        private long epoch;
        private Runnable deferred;
        private final List<Runnable> ends = new ArrayList<>();

        /** Ends the callback and starts the next one. */
        void next() {
            ran();
            ends.forEach(Runnable::run);
            ends.clear();
            epoch++;
        }

        private void ran() {
            Runnable flush = deferred;
            deferred = null;
            if (flush != null) {
                flush.run();
            }
        }

        @Override
        public boolean owned() {
            return running;
        }

        @Override
        public long epoch() {
            return epoch;
        }

        @Override
        public void defer(Runnable flush) {
            deferred = flush;
            epoch++;
        }

        @Override
        public void atEnd(Runnable end) {
            ends.add(end);
        }

        @Override
        public boolean key(String dimension, long[] out) {
            ran();
            out[0] = 1;
            out[1] = epoch;
            return true;
        }

        static BlockState block(int x, int y, int z) {
            if (y < -60) {
                return STONE;
            }
            if (x == 5 && y == 70 && (z == 5 || z == 6)) {
                return CHEST;
            }
            return x == 9 && y == 71 && z == 1 ? SIGN : AIR;
        }

        @Override
        public Blocks blocks(String dimension, int chunkX, int chunkZ, int sectionY) {
            List<Integer> palette = new ArrayList<>();
            short[] indices = new short[EditedContainer.SIZE];
            for (int i = 0; i < indices.length; i++) {
                int id = Block.getId(block(i & 15, sectionY * 16 + (i >> 8), i >> 4 & 15));
                if (!palette.contains(id)) {
                    palette.add(id);
                }
                indices[i] = (short) palette.indexOf(id);
            }
            return new Blocks(palette.stream().mapToInt(i -> i).toArray(), indices);
        }

        @Override
        public String[] biomes(String dimension, int chunkX, int chunkZ, int sectionY) {
            String[] all = new String[EditedContainer.SIZE];
            Arrays.fill(all, "minecraft:plains");
            return all;
        }

        private static CompoundTag entity(String id, int x, int y, int z, int count) {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", id);
            if (count > 0) {
                CompoundTag item = new CompoundTag();
                item.putByte("Slot", (byte) 3);
                item.putString("id", "minecraft:diamond");
                item.putInt("count", count);
                ListTag items = new ListTag();
                items.add(item);
                tag.put("Items", items);
            }
            BlockPos pos = at(x, y, z);
            tag.putInt("x", pos.getX());
            tag.putInt("y", pos.getY());
            tag.putInt("z", pos.getZ());
            return tag;
        }

        @Override
        public byte[] blockEntities(String dimension, int chunkX, int chunkZ) {
            ListTag list = new ListTag();
            list.add(entity("minecraft:chest", 5, 70, 5, 7));
            list.add(entity("minecraft:chest", 5, 70, 6, 9));
            list.add(entity("minecraft:sign", 9, 71, 1, 0));
            CompoundTag root = new CompoundTag();
            root.put("block_entities", list);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                NbtIo.write(root, new DataOutputStream(out));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            return out.toByteArray();
        }

        @Override
        public int[] heights(String dimension, int chunkX, int chunkZ, String heightmap) {
            int[] all = new int[256];
            for (int i = 0; i < all.length; i++) {
                int y = 80;
                while (y > -64 && !Heightmap.Types.valueOf(heightmap).isOpaque().test(block(i & 15, y - 1, i >> 4))) {
                    y--;
                }
                all[i] = y;
            }
            return all;
        }

        @Override
        public byte[][][] light(String dimension, int chunkX, int chunkZ) {
            return null;
        }

        @Override
        public int lightAt(String dimension, int x, int y, int z, boolean sky) {
            return 0;
        }

        @Override
        public void write(String dimension, int chunkX, int chunkZ, List<Section> sections, byte[] blockEntities) {}

        @Override
        public boolean setBlock(String dimension, int x, int y, int z, int state, int flags) {
            return false;
        }

        @Override
        public void tickLater(
                String dimension,
                int x,
                int y,
                int z,
                boolean fluid,
                long delay,
                java.util.function.BooleanSupplier still) {}
    }
}
