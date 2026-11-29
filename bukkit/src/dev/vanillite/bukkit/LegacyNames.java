// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.ClassTransform;
import java.lang.classfile.CodeTransform;
import java.lang.classfile.Opcode;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.lang.classfile.instruction.FieldInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Old names of Bukkit constants that the current API renamed ({@code Enchantment.DURABILITY} is
 * {@code UNBREAKING} since 1.20.5, {@code Attribute.GENERIC_MAX_HEALTH} is {@code MAX_HEALTH} since
 * 1.21.3): a plugin class that reads a constant the API no longer has is rewritten when it is
 * loaded to read the new one, as Paper does for older plugins. Only classes that name one of
 * these API classes are looked at, and only references to missing constants are changed.
 *
 * <p>Also as Paper: {@code Material.values()} in a plugin is the materials without the legacy
 * ones ({@link Materials#modernValues}), so a plugin may ask every value for its key.
 */
final class LegacyNames {
    private LegacyNames() {}

    private static final Map<String, Map<String, String>> RENAMED = Map.of(
            "org/bukkit/enchantments/Enchantment", pairs(
                    "PROTECTION_ENVIRONMENTAL PROTECTION", "PROTECTION_FIRE FIRE_PROTECTION",
                    "PROTECTION_FALL FEATHER_FALLING", "PROTECTION_EXPLOSIONS BLAST_PROTECTION",
                    "PROTECTION_PROJECTILE PROJECTILE_PROTECTION", "OXYGEN RESPIRATION", "WATER_WORKER AQUA_AFFINITY",
                    "DAMAGE_ALL SHARPNESS", "DAMAGE_UNDEAD SMITE", "DAMAGE_ARTHROPODS BANE_OF_ARTHROPODS",
                    "LOOT_BONUS_MOBS LOOTING", "DIG_SPEED EFFICIENCY", "DURABILITY UNBREAKING", "LOOT_BONUS_BLOCKS FORTUNE",
                    "ARROW_DAMAGE POWER", "ARROW_KNOCKBACK PUNCH", "ARROW_FIRE FLAME", "ARROW_INFINITE INFINITY",
                    "LUCK LUCK_OF_THE_SEA"),
            "org/bukkit/potion/PotionEffectType", pairs(
                    "SLOW SLOWNESS", "FAST_DIGGING HASTE", "SLOW_DIGGING MINING_FATIGUE", "INCREASE_DAMAGE STRENGTH",
                    "HEAL INSTANT_HEALTH", "HARM INSTANT_DAMAGE", "JUMP JUMP_BOOST", "CONFUSION NAUSEA",
                    "DAMAGE_RESISTANCE RESISTANCE"),
            "org/bukkit/Particle", pairs(
                    "EXPLOSION_NORMAL POOF", "EXPLOSION_LARGE EXPLOSION", "EXPLOSION_HUGE EXPLOSION_EMITTER",
                    "FIREWORKS_SPARK FIREWORK", "WATER_BUBBLE BUBBLE", "WATER_SPLASH SPLASH", "WATER_WAKE FISHING",
                    "SUSPENDED UNDERWATER", "SUSPENDED_DEPTH UNDERWATER", "CRIT_MAGIC ENCHANTED_HIT", "SMOKE_NORMAL SMOKE",
                    "SMOKE_LARGE LARGE_SMOKE", "SPELL EFFECT", "SPELL_INSTANT INSTANT_EFFECT", "SPELL_MOB ENTITY_EFFECT",
                    "SPELL_WITCH WITCH", "DRIP_WATER DRIPPING_WATER", "DRIP_LAVA DRIPPING_LAVA",
                    "VILLAGER_ANGRY ANGRY_VILLAGER", "VILLAGER_HAPPY HAPPY_VILLAGER", "TOWN_AURA MYCELIUM",
                    "ENCHANTMENT_TABLE ENCHANT", "REDSTONE DUST", "SNOWBALL ITEM_SNOWBALL", "SNOW_SHOVEL ITEM_SNOWBALL",
                    "SLIME ITEM_SLIME", "ITEM_CRACK ITEM", "BLOCK_CRACK BLOCK", "BLOCK_DUST BLOCK", "WATER_DROP RAIN",
                    "MOB_APPEARANCE ELDER_GUARDIAN", "TOTEM TOTEM_OF_UNDYING"),
            "org/bukkit/entity/EntityType", pairs(
                    "DROPPED_ITEM ITEM", "LEASH_HITCH LEASH_KNOT", "ENDER_SIGNAL EYE_OF_ENDER", "SPLASH_POTION POTION",
                    "THROWN_EXP_BOTTLE EXPERIENCE_BOTTLE", "PRIMED_TNT TNT", "FIREWORK FIREWORK_ROCKET",
                    "MINECART_COMMAND COMMAND_BLOCK_MINECART", "MINECART_CHEST CHEST_MINECART",
                    "MINECART_FURNACE FURNACE_MINECART", "MINECART_TNT TNT_MINECART", "MINECART_HOPPER HOPPER_MINECART",
                    "MINECART_MOB_SPAWNER SPAWNER_MINECART", "MUSHROOM_COW MOOSHROOM", "SNOWMAN SNOW_GOLEM",
                    "ENDER_CRYSTAL END_CRYSTAL", "FISHING_HOOK FISHING_BOBBER", "LIGHTNING LIGHTNING_BOLT"),
            // Attributes lost their GENERIC_/PLAYER_/ZOMBIE_/HORSE_ prefixes (rule in rename()).
            "org/bukkit/attribute/Attribute", Map.of());

    private static final byte[][] OWNERS = RENAMED.keySet().stream()
            .map(o -> o.getBytes(StandardCharsets.ISO_8859_1)).toArray(byte[][]::new);
    /** {@code owner.name} → new name, "" when the constant exists or has no new name. */
    private static final Map<String, String> RESOLVED = new ConcurrentHashMap<>();

    private static Map<String, String> pairs(String... pairs) {
        Map<String, String> m = new java.util.HashMap<>();
        for (String p : pairs) {
            String[] s = p.split(" ");
            m.put(s[0], s[1]);
        }
        return Map.copyOf(m);
    }

    private static final byte[] VALUES_TYPE = "()[Lorg/bukkit/Material;".getBytes(StandardCharsets.ISO_8859_1);
    private static final ClassDesc MATERIALS = ClassDesc.of("dev.vanillite.bukkit.Materials");

    private static boolean materialValues(MethodRefEntry m) {
        return m.owner().asInternalName().equals("org/bukkit/Material") && m.name().equalsString("values")
                && m.type().equalsString("()[Lorg/bukkit/Material;");
    }

    /** The class with renamed constants replaced; the same array when nothing needs it. */
    static byte[] rewrite(byte[] bytes, ClassLoader api) {
        if (!mentionsOwner(bytes) && indexOf(bytes, VALUES_TYPE) < 0) {
            return bytes;
        }
        ClassModel model = ClassFile.of().parse(bytes);
        boolean any = false;
        for (PoolEntry e : model.constantPool()) {
            if ((e instanceof FieldRefEntry f && !rename(f, api).isEmpty()) || (e instanceof MethodRefEntry m && materialValues(m))) {
                any = true;
                break;
            }
        }
        if (!any) {
            return bytes;
        }
        CodeTransform code = (cob, ce) -> {
            if (ce instanceof FieldInstruction fi && fi.opcode() == Opcode.GETSTATIC) {
                String to = rename(fi.field(), api);
                if (!to.isEmpty()) {
                    cob.getstatic(fi.owner().asSymbol(), to, fi.typeSymbol());
                    return;
                }
            }
            if (ce instanceof InvokeInstruction ii && ii.opcode() == Opcode.INVOKESTATIC
                    && ii.method() instanceof MethodRefEntry m && materialValues(m)) {
                cob.invokestatic(MATERIALS, "modernValues", MethodTypeDesc.ofDescriptor("()[Lorg/bukkit/Material;"));
                return;
            }
            cob.with(ce);
        };
        return ClassFile.of().transformClass(model, ClassTransform.transformingMethodBodies(code));
    }

    private static boolean mentionsOwner(byte[] bytes) {
        for (byte[] owner : OWNERS) {
            if (indexOf(bytes, owner) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] a, byte[] b) {
        outer:
        for (int i = 0, end = a.length - b.length; i <= end; i++) {
            for (int j = 0; j < b.length; j++) {
                if (a[i + j] != b[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    /** The new name of a field reference to a renamed constant; "" when it needs none. */
    private static String rename(FieldRefEntry f, ClassLoader api) {
        String owner = f.owner().asInternalName();
        Map<String, String> table = RENAMED.get(owner);
        if (table == null) {
            return "";
        }
        String name = f.name().stringValue();
        return RESOLVED.computeIfAbsent(owner + '.' + name, k -> {
            if (exists(owner, name, api)) {
                return "";
            }
            String to = table.get(name);
            if (to == null && owner.equals("org/bukkit/attribute/Attribute")) {
                for (String prefix : List.of("GENERIC_", "PLAYER_", "ZOMBIE_", "HORSE_")) {
                    if (name.startsWith(prefix)) {
                        to = name.substring(prefix.length());
                    }
                }
            }
            return to != null && exists(owner, to, api) ? to : "";
        });
    }

    private static boolean exists(String owner, String field, ClassLoader api) {
        try {
            Class.forName(owner.replace('/', '.'), false, api).getField(field);
            return true;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }
}
