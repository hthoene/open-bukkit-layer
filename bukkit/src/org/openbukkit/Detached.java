// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.constant.ClassDesc;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * NMS mode: Bukkit views of Mojang players that are not in any world ({@link DetachedHuman},
 * {@link DetachedPlayer}) and the class-load rewrite that lets plugin classes extend them,
 * CraftBukkit's entity classes ({@link OpenEntity}, {@link OpenLivingEntity}, {@link OpenMob}) and
 * CraftBukkit's block state ({@link OpenBlockState}).
 */
final class Detached {
    private Detached() {}

    private static final String CRAFT_PLAYER = "org/bukkit/craftbukkit/entity/CraftPlayer";
    private static final String CRAFT_HUMAN = "org/bukkit/craftbukkit/entity/CraftHumanEntity";
    private static final byte[] PLAYER_NAME = CRAFT_PLAYER.getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] HUMAN_NAME = CRAFT_HUMAN.getBytes(StandardCharsets.ISO_8859_1);
    private static final String CRAFT_BLOCK_STATE = "org/bukkit/craftbukkit/block/CraftBlockState";
    private static final byte[] BLOCK_STATE_NAME = CRAFT_BLOCK_STATE.getBytes(StandardCharsets.ISO_8859_1);
    private static final String CRAFT_ENTITY = "org/bukkit/craftbukkit/entity/CraftEntity";
    private static final String CRAFT_LIVING = "org/bukkit/craftbukkit/entity/CraftLivingEntity";
    private static final String CRAFT_MOB = "org/bukkit/craftbukkit/entity/CraftMob";
    private static final byte[][] NAMES = {
        PLAYER_NAME,
        HUMAN_NAME,
        BLOCK_STATE_NAME,
        CRAFT_ENTITY.getBytes(StandardCharsets.ISO_8859_1),
        CRAFT_LIVING.getBytes(StandardCharsets.ISO_8859_1),
        CRAFT_MOB.getBytes(StandardCharsets.ISO_8859_1)
    };
    private static final byte[] CRAFT_PREFIX = "org/bukkit/craftbukkit/".getBytes(StandardCharsets.ISO_8859_1);

    /** The world a Mojang entity's level stands for; the main world when there is none. */
    static VWorld world(net.minecraft.world.entity.Entity handle) {
        String dimension = handle.level() == null
                ? null
                : handle.level().dimension().identifier().toString();
        VWorld first = null;
        for (org.bukkit.World w : Layer.server.getWorlds()) {
            VWorld v = (VWorld) w;
            if (first == null) {
                first = v;
            }
            if (v.dimensionKey().equals(dimension)) {
                return v;
            }
        }
        return first;
    }

    /** The view of a detached player's own menu (CraftBukkit's {@code getOpenInventory()}). */
    static org.bukkit.inventory.InventoryView view(
            org.bukkit.entity.HumanEntity human, net.minecraft.world.entity.player.Player handle) {
        return DetachedView.create(human, handle.containerMenu);
    }

    /**
     * A plugin class whose superclass is {@code CraftPlayer} or {@code CraftHumanEntity} (a
     * plugin's own Bukkit view of a Mojang player, built with Paper's constructor {@code
     * (CraftServer, handle)}) gets the generated {@code DetachedPlayer$Open} or {@code
     * DetachedHuman$Open} as its superclass instead, which has that constructor and Paper's
     * {@code server} and {@code entity} fields; likewise one whose superclass is {@code
     * CraftEntity}, {@code CraftLivingEntity} or {@code CraftMob} (a plugin's view of its own
     * Mojang entity: BigDoors, MyPet, SimplePets) gets {@code OpenEntity$Open}, {@code
     * OpenLivingEntity$Open} or {@code OpenMob$Open}; one whose superclass is {@code CraftBlockState}
     * (Axiom's state of a block it places) gets {@code OpenBlockState$Open}, which has Paper's
     * constructor {@code (World, BlockPos, BlockState)}. Only the superclass and the super constructor
     * calls change, in the constant pool, so the class's stack maps stay valid. Other classes
     * come back unchanged.
     */
    static byte[] rewrite(byte[] bytes) {
        if (!NmsMode.running() || !LegacyNames.containsAny(bytes, CRAFT_PREFIX, NAMES)) {
            return bytes;
        }
        try {
            return rewritten(bytes);
        } catch (RuntimeException e) {
            return bytes;
        }
    }

    private static byte[] rewritten(byte[] in) {
        int count = u2(in, 8);
        int[] offsets = new int[count];
        int pos = 10;
        for (int i = 1; i < count; i++) {
            offsets[i] = pos;
            int tag = in[pos] & 0xff;
            pos += switch (tag) {
                case 1 -> 3 + u2(in, pos + 1);
                case 3, 4, 9, 10, 11, 12, 17, 18 -> 5;
                case 5, 6 -> 9;
                case 7, 8, 16, 19, 20 -> 3;
                case 15 -> 4;
                default -> throw new IllegalArgumentException("constant pool tag " + tag);
            };
            if (tag == 5 || tag == 6) {
                i++;
            }
        }
        int end = pos;
        int superIndex = u2(in, end + 4);
        String parent = className(in, offsets, superIndex);
        Class<?> open;
        if (CRAFT_PLAYER.equals(parent)) {
            open = Impl.open(DetachedPlayer.class, ClassDesc.of("net.minecraft.server.level.ServerPlayer"));
        } else if (CRAFT_HUMAN.equals(parent)) {
            open = Impl.open(DetachedHuman.class, ClassDesc.of("net.minecraft.world.entity.player.Player"));
        } else if (CRAFT_ENTITY.equals(parent)) {
            open = Impl.open(OpenEntity.class, ClassDesc.of("net.minecraft.world.entity.Entity"));
        } else if (CRAFT_LIVING.equals(parent)) {
            open = Impl.open(OpenLivingEntity.class, ClassDesc.of("net.minecraft.world.entity.LivingEntity"));
        } else if (CRAFT_MOB.equals(parent)) {
            open = Impl.open(OpenMob.class, ClassDesc.of("net.minecraft.world.entity.Mob"));
        } else if (CRAFT_BLOCK_STATE.equals(parent)) {
            open = Impl.extensible(OpenBlockState.class);
        } else {
            return in;
        }
        byte[] name = open.getName().replace('.', '/').getBytes(StandardCharsets.ISO_8859_1);
        byte[] out = new byte[in.length + 3 + name.length + 3];
        System.arraycopy(in, 0, out, 0, end);
        int utf = count;
        int cls = count + 1;
        put2(out, 8, count + 2);
        // Methodref <init> of the old superclass: now of the new one.
        Map<Integer, Boolean> init = new HashMap<>();
        for (int i = 1; i < count; i++) {
            int at = offsets[i];
            if (at == 0 || (in[at] & 0xff) != 10 || u2(in, at + 1) != superIndex) {
                continue;
            }
            int nameAndType = offsets[u2(in, at + 3)];
            if (init.computeIfAbsent(u2(in, nameAndType + 1), n -> "<init>".equals(utf8(in, offsets, n)))) {
                put2(out, at + 1, cls);
            }
        }
        int p = end;
        out[p++] = 1;
        put2(out, p, name.length);
        p += 2;
        System.arraycopy(name, 0, out, p, name.length);
        p += name.length;
        out[p++] = 7;
        put2(out, p, utf);
        p += 2;
        System.arraycopy(in, end, out, p, in.length - end);
        put2(out, p + 4, cls);
        return out;
    }

    private static String className(byte[] in, int[] offsets, int index) {
        if (index <= 0 || index >= offsets.length || (in[offsets[index]] & 0xff) != 7) {
            return null;
        }
        return utf8(in, offsets, u2(in, offsets[index] + 1));
    }

    /** An ASCII Utf8 entry (class and member names here); null for another entry. */
    private static String utf8(byte[] in, int[] offsets, int index) {
        int at = offsets[index];
        if ((in[at] & 0xff) != 1) {
            return null;
        }
        return new String(in, at + 3, u2(in, at + 1), StandardCharsets.ISO_8859_1);
    }

    private static int u2(byte[] b, int at) {
        return ((b[at] & 0xff) << 8) | (b[at + 1] & 0xff);
    }

    private static void put2(byte[] b, int at, int v) {
        b[at] = (byte) (v >> 8);
        b[at + 1] = (byte) v;
    }
}
