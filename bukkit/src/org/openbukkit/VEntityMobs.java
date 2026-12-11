// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static org.openbukkit.VEntityKinds.b;
import static org.openbukkit.VEntityKinds.bool;
import static org.openbukkit.VEntityKinds.integer;
import static org.openbukkit.VEntityKinds.merge;
import static org.openbukkit.VEntityKinds.nbt;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import io.papermc.paper.potion.SuspiciousEffectEntry;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * The entity kinds of mobs: breeding, taming, sitting, collars, leashes and buckets, then each
 * mob type's own data (variants, villager data, conversions, bee and fox data, ...), all
 * as Vanilla saves it.
 */
final class VEntityMobs {
    private VEntityMobs() {}

    static void register() {
        VEntityKinds.register(Breedable.class, KBreedable.class);
        VEntityKinds.register(Animals.class, KAnimals.class);
        VEntityKinds.register(Tameable.class, KTameable.class);
        VEntityKinds.register(
                Sittable.class, KSittable.class, EntityType.PANDA, EntityType.CAMEL, EntityType.CAMEL_HUSK);
        VEntityKinds.register(io.papermc.paper.entity.CollarColorable.class, KCollarColorable.class);
        VEntityKinds.register(io.papermc.paper.entity.Leashable.class, KLeashable.class);
        VEntityKinds.register(io.papermc.paper.entity.Bucketable.class, KBucketable.class);
        VEntityKinds.register(Mob.class, KMob.class);
        VEntityKinds.register(Wolf.class, KWolf.class);
        VEntityKinds.register(Cat.class, KCat.class);
        VEntityKinds.register(Chicken.class, KChicken.class);
        VEntityKinds.register(Cow.class, KCow.class);
        VEntityKinds.register(Pig.class, KPig.class);
        VEntityKinds.register(Frog.class, KFrog.class);
        VEntityKinds.register(ZombieNautilus.class, KZombieNautilus.class);
        VEntityKinds.register(Salmon.class, KSalmon.class);
        VEntityKinds.register(AbstractHorse.class, KAbstractHorse.class);
        VEntityKinds.register(Horse.class, KHorse.class);
        VEntityKinds.register(ChestedHorse.class, KChestedHorse.class);
        VEntityKinds.register(Llama.class, KLlama.class);
        VEntityKinds.register(SkeletonHorse.class, KSkeletonHorse.class);
        VEntityKinds.register(Villager.class, KVillager.class);
        VEntityKinds.register(WanderingTrader.class, KWanderingTrader.class);
        VEntityKinds.register(Zombie.class, KZombie.class);
        VEntityKinds.register(ZombieVillager.class, KZombieVillager.class);
        VEntityKinds.register(PigZombie.class, KPigZombie.class);
        VEntityKinds.register(AbstractSkeleton.class, KAbstractSkeleton.class);
        VEntityKinds.register(Skeleton.class, KSkeleton.class);
        VEntityKinds.register(Sheep.class, KSheep.class);
        VEntityKinds.register(Bogged.class, KBogged.class);
        VEntityKinds.register(Fox.class, KFox.class);
        VEntityKinds.register(Bee.class, KBee.class);
        VEntityKinds.register(Panda.class, KPanda.class);
        VEntityKinds.register(Rabbit.class, KRabbit.class);
        VEntityKinds.register(Parrot.class, KParrot.class);
        VEntityKinds.register(Axolotl.class, KAxolotl.class);
        VEntityKinds.register(Goat.class, KGoat.class);
        VEntityKinds.register(Turtle.class, KTurtle.class);
        VEntityKinds.register(Dolphin.class, KDolphin.class);
        VEntityKinds.register(PufferFish.class, KPufferFish.class);
        VEntityKinds.register(TropicalFish.class, KTropicalFish.class);
        VEntityKinds.register(MushroomCow.class, KMushroomCow.class);
        VEntityKinds.register(IronGolem.class, KIronGolem.class);
        VEntityKinds.register(Snowman.class, KSnowman.class);
        VEntityKinds.register(Enderman.class, KEnderman.class);
        VEntityKinds.register(Endermite.class, KEndermite.class);
        VEntityKinds.register(Phantom.class, KPhantom.class);
        VEntityKinds.register(PiglinAbstract.class, KPiglinAbstract.class);
        VEntityKinds.register(Piglin.class, KPiglin.class);
        VEntityKinds.register(Hoglin.class, KHoglin.class);
        VEntityKinds.register(Raider.class, KRaider.class);
        VEntityKinds.register(Vindicator.class, KVindicator.class);
        VEntityKinds.register(Ravager.class, KRavager.class);
        VEntityKinds.register(Shulker.class, KShulker.class);
        VEntityKinds.register(Vex.class, KVex.class);
        VEntityKinds.register(GlowSquid.class, KGlowSquid.class);
        VEntityKinds.register(Bat.class, KBat.class);
        VEntityKinds.register(Wither.class, KWither.class);
        VEntityKinds.register(Ghast.class, KGhast.class);
        VEntityKinds.register(Allay.class, KAllay.class);
        VEntityKinds.register(Armadillo.class, KArmadillo.class);
        VEntityKinds.register(Creaking.class, KCreaking.class);
        VEntityKinds.register(Ocelot.class, KOcelot.class);
    }

    // ----- Shared helpers

    static DyeColor dye(Object v, DyeColor fallback) {
        if (v instanceof Number n && n.intValue() >= 0 && n.intValue() < DyeColor.values().length) {
            return DyeColor.values()[n.intValue()];
        }
        return fallback;
    }

    static <E extends Enum<E>> E byId(E[] all, Object v, E fallback) {
        return v instanceof Number n && n.intValue() >= 0 && n.intValue() < all.length ? all[n.intValue()] : fallback;
    }

    /** A registry value stored under a key (Vanilla's {@code variant}, {@code sound_variant}). */
    static <T extends Keyed> T variant(Entity e, String key, RegistryKey<T> registry) {
        return VEntityKinds.registry(registry, nbt(e).get(key));
    }

    /** The sound variants' entries as the server loaded them, by registry and entry. */
    private static final Map<String, com.google.gson.JsonObject> SOUND_SETS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A sound of the sound variant of a pig, cow, chicken, cat or wolf ({@code field}, e.g.
     * {@code death_sound}): from the adult or baby set of its registry entry (a cow's entry is
     * one set); null for other entities or without the data.
     */
    static Sound variantSound(Entity e, String field) {
        RegistryKey<?> registry = switch (e) {
            case Pig ignored -> RegistryKey.PIG_SOUND_VARIANT;
            case Cow ignored -> RegistryKey.COW_SOUND_VARIANT;
            case Chicken ignored -> RegistryKey.CHICKEN_SOUND_VARIANT;
            case Cat ignored -> RegistryKey.CAT_SOUND_VARIANT;
            case Wolf ignored -> RegistryKey.WOLF_SOUND_VARIANT;
            default -> null;
        };
        if (registry == null || !(nbt(e).get("sound_variant") instanceof String entry)) {
            return null;
        }
        String name = registry.key().asString();
        com.google.gson.JsonObject set =
                SOUND_SETS.computeIfAbsent(name + " " + entry, k -> VWorld.registryEntry(name, entry));
        boolean baby = e instanceof Ageable a && !a.isAdult();
        com.google.gson.JsonObject sounds =
                set.get(baby ? "baby_sounds" : "adult_sounds") instanceof com.google.gson.JsonObject o ? o : set;
        if (!(sounds.get(field) instanceof com.google.gson.JsonPrimitive p)) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(p.getAsString());
        return key == null
                ? null
                : io.papermc.paper.registry.RegistryAccess.registryAccess()
                        .getRegistry(RegistryKey.SOUND_EVENT)
                        .get(key);
    }

    static void putVariant(Entity e, String key, Keyed value) {
        merge(e, key, VEntityKinds.key(VEntityKinds.notNull(value, "Variant")));
    }

    static void setPos(Entity e, String key, Location at, String what) {
        if (at == null) {
            VEntityKinds.noRemove(e, key, what);
            return;
        }
        VEntityKinds.sameWorld(e, at);
        merge(e, key, VEntityKinds.posNbt(at));
    }

    static Map<?, ?> villagerData(Entity e) {
        return nbt(e).get("VillagerData") instanceof Map<?, ?> m ? m : Map.of();
    }

    static void setVillagerData(Entity e, String key, Object value) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(key, value);
        merge(e, "VillagerData", m);
    }

    static Villager.Profession profession(Entity e) {
        Villager.Profession p = VEntityKinds.registry(
                RegistryKey.VILLAGER_PROFESSION, villagerData(e).get("profession"));
        return p == null ? VEntityKinds.registry(RegistryKey.VILLAGER_PROFESSION, "minecraft:none") : p;
    }

    static Villager.Type villagerType(Entity e) {
        Villager.Type t =
                VEntityKinds.registry(RegistryKey.VILLAGER_TYPE, villagerData(e).get("type"));
        return t == null ? VEntityKinds.registry(RegistryKey.VILLAGER_TYPE, "minecraft:plains") : t;
    }

    static AttributeInstance attribute(LivingEntity e, Attribute a) {
        AttributeInstance i = VEntity.attributeQuiet(e, a);
        if (i == null) {
            throw new UnsupportedOperationException("The entity has no attribute " + a.getKey());
        }
        return i;
    }

    // ----- Breeding, taming, sitting, collars, leashes, buckets

    public interface KBreedable extends Breedable {
        @Override
        default boolean getAgeLock() {
            return bool(this, "AgeLocked");
        }

        @Override
        default void setAgeLock(boolean lock) {
            merge(this, "AgeLocked", b(lock));
        }

        @Override
        default boolean canBreed() {
            return getAge() == 0;
        }

        @Override
        default void setBreed(boolean breed) {
            if (breed) {
                merge(this, "Age", 0);
            } else if (isAdult()) {
                merge(this, "Age", 6000);
            }
        }
    }

    public interface KAnimals extends Animals {
        @Override
        default UUID getBreedCause() {
            return VEntityKinds.uuid(nbt(this).get("LoveCause"));
        }

        @Override
        default void setBreedCause(UUID cause) {
            if (cause == null) {
                VEntityKinds.noRemove(this, "LoveCause", "a breed cause");
                return;
            }
            merge(this, "LoveCause", VEntityKinds.uuidNbt(cause));
        }

        @Override
        default boolean isLoveMode() {
            return getLoveModeTicks() > 0;
        }

        @Override
        default int getLoveModeTicks() {
            return integer(this, "InLove", 0);
        }

        @Override
        default void setLoveModeTicks(int ticks) {
            if (ticks < 0) {
                throw new IllegalArgumentException("Love mode ticks must not be negative");
            }
            merge(this, "InLove", ticks);
        }
    }

    public interface KTameable extends Tameable {
        @Override
        default void setOwner(AnimalTamer owner) {
            if (owner == null) {
                VEntityKinds.noRemove(this, "Owner", "a tamed animal's owner");
                return;
            }
            merge(this, "Owner", VEntityKinds.uuidNbt(owner.getUniqueId()));
        }
    }

    public interface KSittable extends Sittable {
        @Override
        default boolean isSitting() {
            return bool(this, "Sitting");
        }

        @Override
        default void setSitting(boolean sitting) {
            merge(this, "Sitting", b(sitting));
        }
    }

    public interface KCollarColorable extends io.papermc.paper.entity.CollarColorable {
        @Override
        default DyeColor getCollarColor() {
            return dye(nbt(this).get("CollarColor"), DyeColor.RED);
        }

        @Override
        default void setCollarColor(DyeColor color) {
            merge(this, "CollarColor", (byte)
                    VEntityKinds.notNull(color, "Color").ordinal());
        }
    }

    public interface KLeashable extends io.papermc.paper.entity.Leashable {
        @Override
        default boolean setLeashHolder(Entity holder) {
            return VEntity.leash(this, holder);
        }

        @Override
        default boolean isLeashed() {
            return nbt(this).get("leash") != null;
        }

        @Override
        default Entity getLeashHolder() {
            Object leash = nbt(this).get("leash");
            if (leash == null) {
                throw VEntity.answer("Entity not leashed");
            }
            if (VEntityKinds.uuid(leash) != null) {
                return VEntityKinds.entity(VEntityKinds.uuid(leash));
            }
            Location knot = VEntityKinds.pos(this, leash);
            if (knot != null) {
                for (Entity e : getWorld().getNearbyEntities(knot.add(0.5, 0.5, 0.5), 0.5, 0.5, 0.5)) {
                    if (e.getType() == EntityType.LEASH_KNOT) {
                        return e;
                    }
                }
            }
            return null;
        }
    }

    public interface KBucketable extends io.papermc.paper.entity.Bucketable {
        @Override
        default boolean isFromBucket() {
            return bool(this, "FromBucket");
        }

        @Override
        default void setFromBucket(boolean fromBucket) {
            merge(this, "FromBucket", b(fromBucket));
        }

        @Override
        default ItemStack getBaseBucketItem() {
            Material m = Material.matchMaterial(getType().getKey().getKey() + "_bucket");
            return m == null ? ItemStack.empty() : ItemStack.of(m);
        }
    }

    public interface KMob extends Mob {
        @Override
        default boolean isLeftHanded() {
            return bool(this, "LeftHanded");
        }

        @Override
        default void setLeftHanded(boolean left) {
            merge(this, "LeftHanded", b(left));
        }

        @Override
        default com.destroystokyo.paper.entity.Pathfinder getPathfinder() {
            return new VPathfinder(this);
        }

        @Override
        default void lookAt(org.bukkit.Location at) {
            lookAt(at.getX(), at.getY(), at.getZ());
        }

        @Override
        default void lookAt(org.bukkit.Location at, float yawSpeed, float pitchMax) {
            lookAt(at.getX(), at.getY(), at.getZ(), yawSpeed, pitchMax);
        }

        @Override
        default void lookAt(org.bukkit.entity.Entity at) {
            lookAt(at, -1, -1);
        }

        @Override
        default void lookAt(org.bukkit.entity.Entity at, float yawSpeed, float pitchMax) {
            org.bukkit.Location l =
                    at instanceof org.bukkit.entity.LivingEntity e ? e.getEyeLocation() : at.getLocation();
            lookAt(l.getX(), l.getY(), l.getZ(), yawSpeed, pitchMax);
        }

        @Override
        default void lookAt(double x, double y, double z) {
            lookAt(x, y, z, -1, -1);
        }

        @Override
        default void lookAt(double x, double y, double z, float yawSpeed, float pitchMax) {
            VPathfinder.lookAt(this, x, y, z, yawSpeed, pitchMax);
        }
    }

    // ----- Variants

    public interface KWolf extends Wolf {
        @Override
        default Wolf.Variant getVariant() {
            return variant(this, "variant", RegistryKey.WOLF_VARIANT);
        }

        @Override
        default void setVariant(Wolf.Variant v) {
            putVariant(this, "variant", v);
        }

        @Override
        default Wolf.SoundVariant getSoundVariant() {
            return variant(this, "sound_variant", RegistryKey.WOLF_SOUND_VARIANT);
        }

        @Override
        default void setSoundVariant(Wolf.SoundVariant v) {
            putVariant(this, "sound_variant", v);
        }
    }

    public interface KCat extends Cat {
        @Override
        default Cat.Type getCatType() {
            return variant(this, "variant", RegistryKey.CAT_VARIANT);
        }

        @Override
        default void setCatType(Cat.Type v) {
            putVariant(this, "variant", v);
        }

        @Override
        default Cat.SoundVariant getSoundVariant() {
            return variant(this, "sound_variant", RegistryKey.CAT_SOUND_VARIANT);
        }

        @Override
        default void setSoundVariant(Cat.SoundVariant v) {
            putVariant(this, "sound_variant", v);
        }
    }

    public interface KChicken extends Chicken {
        @Override
        default Chicken.Variant getVariant() {
            return variant(this, "variant", RegistryKey.CHICKEN_VARIANT);
        }

        @Override
        default void setVariant(Chicken.Variant v) {
            putVariant(this, "variant", v);
        }

        @Override
        default Chicken.SoundVariant getSoundVariant() {
            return variant(this, "sound_variant", RegistryKey.CHICKEN_SOUND_VARIANT);
        }

        @Override
        default void setSoundVariant(Chicken.SoundVariant v) {
            putVariant(this, "sound_variant", v);
        }

        @Override
        default boolean isChickenJockey() {
            return bool(this, "IsChickenJockey");
        }

        @Override
        default void setIsChickenJockey(boolean jockey) {
            merge(this, "IsChickenJockey", b(jockey));
        }

        @Override
        default int getEggLayTime() {
            return integer(this, "EggLayTime", 0);
        }

        @Override
        default void setEggLayTime(int ticks) {
            merge(this, "EggLayTime", ticks);
        }
    }

    public interface KCow extends Cow {
        @Override
        default Cow.Variant getVariant() {
            return variant(this, "variant", RegistryKey.COW_VARIANT);
        }

        @Override
        default void setVariant(Cow.Variant v) {
            putVariant(this, "variant", v);
        }

        @Override
        default Cow.SoundVariant getSoundVariant() {
            return variant(this, "sound_variant", RegistryKey.COW_SOUND_VARIANT);
        }

        @Override
        default void setSoundVariant(Cow.SoundVariant v) {
            putVariant(this, "sound_variant", v);
        }
    }

    public interface KPig extends Pig {
        @Override
        default Pig.Variant getVariant() {
            return variant(this, "variant", RegistryKey.PIG_VARIANT);
        }

        @Override
        default void setVariant(Pig.Variant v) {
            putVariant(this, "variant", v);
        }

        @Override
        default Pig.SoundVariant getSoundVariant() {
            return variant(this, "sound_variant", RegistryKey.PIG_SOUND_VARIANT);
        }

        @Override
        default void setSoundVariant(Pig.SoundVariant v) {
            putVariant(this, "sound_variant", v);
        }
    }

    public interface KFrog extends Frog {
        @Override
        default Frog.Variant getVariant() {
            return variant(this, "variant", RegistryKey.FROG_VARIANT);
        }

        @Override
        default void setVariant(Frog.Variant v) {
            putVariant(this, "variant", v);
        }
    }

    public interface KZombieNautilus extends ZombieNautilus {
        @Override
        default ZombieNautilus.Variant getVariant() {
            return variant(this, "variant", RegistryKey.ZOMBIE_NAUTILUS_VARIANT);
        }

        @Override
        default void setVariant(ZombieNautilus.Variant v) {
            putVariant(this, "variant", v);
        }
    }

    public interface KSalmon extends Salmon {
        @Override
        default Salmon.Variant getVariant() {
            Salmon.Variant v =
                    VEntityKinds.named(Salmon.Variant.class, nbt(this).get("type"));
            return v == null ? Salmon.Variant.MEDIUM : v;
        }

        @Override
        default void setVariant(Salmon.Variant v) {
            merge(this, "type", VEntityKinds.name(VEntityKinds.notNull(v, "Variant")));
        }
    }

    // ----- Horses

    public interface KAbstractHorse extends AbstractHorse {
        @Override
        default Horse.Variant getVariant() {
            return switch (getType()) {
                case DONKEY -> Horse.Variant.DONKEY;
                case MULE -> Horse.Variant.MULE;
                case ZOMBIE_HORSE -> Horse.Variant.UNDEAD_HORSE;
                case SKELETON_HORSE -> Horse.Variant.SKELETON_HORSE;
                case LLAMA, TRADER_LLAMA -> Horse.Variant.LLAMA;
                case CAMEL, CAMEL_HUSK -> Horse.Variant.CAMEL;
                default -> Horse.Variant.HORSE;
            };
        }

        @Override
        default int getDomestication() {
            return integer(this, "Temper", 0);
        }

        @Override
        default void setDomestication(int temper) {
            if (temper < 0 || temper > getMaxDomestication()) {
                throw new IllegalArgumentException("Domestication must be between 0 and " + getMaxDomestication());
            }
            merge(this, "Temper", temper);
        }

        @Override
        default double getJumpStrength() {
            return attribute(this, Attribute.JUMP_STRENGTH).getBaseValue();
        }

        @Override
        default void setJumpStrength(double strength) {
            if (strength < 0) {
                throw new IllegalArgumentException("Jump strength must not be negative");
            }
            attribute(this, Attribute.JUMP_STRENGTH).setBaseValue(strength);
        }

        @Override
        default boolean isEatingHaystack() {
            return bool(this, "EatingHaystack");
        }

        @Override
        default void setEatingHaystack(boolean eating) {
            merge(this, "EatingHaystack", b(eating));
        }
    }

    public interface KHorse extends Horse {
        @Override
        default Horse.Color getColor() {
            return byId(Horse.Color.values(), integer(this, "Variant", 0) & 0xff, Horse.Color.WHITE);
        }

        @Override
        default void setColor(Horse.Color color) {
            int v = integer(this, "Variant", 0);
            merge(
                    this,
                    "Variant",
                    v & ~0xff | VEntityKinds.notNull(color, "Color").ordinal());
        }

        @Override
        default Horse.Style getStyle() {
            return byId(Horse.Style.values(), integer(this, "Variant", 0) >> 8 & 0xff, Horse.Style.NONE);
        }

        @Override
        default void setStyle(Horse.Style style) {
            int v = integer(this, "Variant", 0);
            merge(
                    this,
                    "Variant",
                    v & 0xff | VEntityKinds.notNull(style, "Style").ordinal() << 8);
        }

        /** A horse never carries a chest (Paper: false). */
        @Override
        default boolean isCarryingChest() {
            return false;
        }

        /** As on Paper: only donkeys, mules and llamas carry chests. */
        @Override
        default void setCarryingChest(boolean chest) {
            throw new UnsupportedOperationException("Not supported.");
        }
    }

    public interface KChestedHorse extends ChestedHorse {
        @Override
        default boolean isCarryingChest() {
            return bool(this, "ChestedHorse");
        }

        @Override
        default void setCarryingChest(boolean chest) {
            merge(this, "ChestedHorse", b(chest));
        }
    }

    public interface KLlama extends Llama {
        @Override
        default Llama.Color getColor() {
            return byId(Llama.Color.values(), nbt(this).get("Variant"), Llama.Color.CREAMY);
        }

        @Override
        default void setColor(Llama.Color color) {
            merge(this, "Variant", VEntityKinds.notNull(color, "Color").ordinal());
        }

        @Override
        default int getStrength() {
            return integer(this, "Strength", 1);
        }

        @Override
        default void setStrength(int strength) {
            if (strength < 1 || strength > 5) {
                throw new IllegalArgumentException("Strength must be between 1 and 5");
            }
            merge(this, "Strength", strength);
        }
    }

    public interface KSkeletonHorse extends SkeletonHorse {
        @Override
        default boolean isTrapped() {
            return bool(this, "SkeletonTrap");
        }

        @Override
        default void setTrapped(boolean trapped) {
            merge(this, "SkeletonTrap", b(trapped));
        }

        @Override
        default int getTrapTime() {
            return integer(this, "SkeletonTrapTime", 0);
        }

        @Override
        default void setTrapTime(int ticks) {
            merge(this, "SkeletonTrapTime", ticks);
        }
    }

    // ----- Villagers and wandering traders

    /** Vanilla's gossip type names, by Paper's reputation type. */
    static String gossip(ReputationType type) {
        return type.name().toLowerCase(Locale.ROOT);
    }

    static Map<UUID, Reputation> reputations(Entity e) {
        Map<UUID, Map<ReputationType, Integer>> by = new LinkedHashMap<>();
        if (nbt(e).get("Gossips") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> g
                        && VEntityKinds.uuid(g.get("Target")) != null
                        && g.get("Value") instanceof Number v) {
                    ReputationType t = VEntityKinds.named(ReputationType.class, g.get("Type"));
                    if (t != null) {
                        by.computeIfAbsent(VEntityKinds.uuid(g.get("Target")), k -> new EnumMap<>(ReputationType.class))
                                .merge(t, v.intValue(), Integer::sum);
                    }
                }
            }
        }
        Map<UUID, Reputation> out = new LinkedHashMap<>();
        by.forEach((id, values) -> out.put(id, new Reputation(values)));
        return out;
    }

    static void setReputations(Entity e, Map<UUID, Reputation> reputations) {
        List<Object> gossips = new ArrayList<>();
        reputations.forEach((id, rep) -> {
            for (ReputationType t : ReputationType.values()) {
                if (rep.hasReputationSet(t) && rep.getReputation(t) != 0) {
                    Map<String, Object> g = new LinkedHashMap<>();
                    g.put("Type", gossip(t));
                    g.put("Target", VEntityKinds.uuidNbt(id));
                    g.put("Value", rep.getReputation(t));
                    gossips.add(g);
                }
            }
        });
        merge(e, "Gossips", gossips);
    }

    public interface KVillager extends Villager {
        @Override
        default Villager.Profession getProfession() {
            return profession(this);
        }

        @Override
        default void setProfession(Villager.Profession profession) {
            setVillagerData(this, "profession", VEntityKinds.key(VEntityKinds.notNull(profession, "Profession")));
        }

        @Override
        default Villager.Type getVillagerType() {
            return villagerType(this);
        }

        @Override
        default void setVillagerType(Villager.Type type) {
            setVillagerData(this, "type", VEntityKinds.key(VEntityKinds.notNull(type, "Type")));
        }

        @Override
        default int getVillagerLevel() {
            return villagerData(this).get("level") instanceof Number n ? n.intValue() : 1;
        }

        @Override
        default void setVillagerLevel(int level) {
            if (level < 1 || level > 5) {
                throw new IllegalArgumentException("Level must be between 1 and 5");
            }
            setVillagerData(this, "level", level);
        }

        @Override
        default int getVillagerExperience() {
            return integer(this, "Xp", 0);
        }

        @Override
        default void setVillagerExperience(int xp) {
            if (xp < 0) {
                throw new IllegalArgumentException("Experience must not be negative");
            }
            merge(this, "Xp", xp);
        }

        @Override
        default int getRestocksToday() {
            return integer(this, "RestocksToday", 0);
        }

        @Override
        default void setRestocksToday(int restocks) {
            merge(this, "RestocksToday", restocks);
        }

        @Override
        default Reputation getReputation(UUID id) {
            Reputation r = reputations(this).get(VEntityKinds.notNull(id, "UUID"));
            return r == null ? new Reputation() : r;
        }

        @Override
        default Map<UUID, Reputation> getReputations() {
            return reputations(this);
        }

        @Override
        default void setReputation(UUID id, Reputation reputation) {
            Map<UUID, Reputation> all = reputations(this);
            all.put(VEntityKinds.notNull(id, "UUID"), VEntityKinds.notNull(reputation, "Reputation"));
            VEntityMobs.setReputations(this, all);
        }

        @Override
        default void setReputations(Map<UUID, Reputation> reputations) {
            Map<UUID, Reputation> all = reputations(this);
            all.putAll(reputations);
            VEntityMobs.setReputations(this, all);
        }

        @Override
        default void clearReputations() {
            merge(this, "Gossips", List.of());
        }
    }

    public interface KWanderingTrader extends WanderingTrader {
        @Override
        default int getDespawnDelay() {
            return integer(this, "DespawnDelay", 0);
        }

        @Override
        default void setDespawnDelay(int ticks) {
            merge(this, "DespawnDelay", ticks);
        }

        @Override
        default Location getWanderingTowards() {
            return VEntityKinds.pos(this, nbt(this).get("wander_target"));
        }

        @Override
        default void setWanderingTowards(Location at) {
            setPos(this, "wander_target", at, "a trader's wander target");
        }
    }

    // ----- Zombies and skeletons

    public interface KZombie extends Zombie {
        @Override
        default boolean canBreakDoors() {
            return bool(this, "CanBreakDoors");
        }

        @Override
        default void setCanBreakDoors(boolean flag) {
            merge(this, "CanBreakDoors", b(flag));
        }

        @Override
        default boolean isConverting() {
            return integer(this, "DrownedConversionTime", -1) > -1;
        }

        @Override
        default int getConversionTime() {
            if (!isConverting()) {
                throw VEntity.answer("The entity is not converting");
            }
            return integer(this, "DrownedConversionTime", -1);
        }

        @Override
        default void setConversionTime(int ticks) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("DrownedConversionTime", ticks < 0 ? -1 : ticks);
            if (ticks < 0) {
                m.put("InWaterTime", 0);
            }
            merge(this, m);
        }

        @Override
        default boolean isDrowning() {
            return isConverting();
        }

        @Override
        default void startDrowning(int ticks) {
            setConversionTime(ticks);
        }

        @Override
        default void stopDrowning() {
            setConversionTime(-1);
        }
    }

    public interface KZombieVillager extends ZombieVillager, KZombie {
        @Override
        default Villager.Profession getVillagerProfession() {
            return profession(this);
        }

        @Override
        default void setVillagerProfession(Villager.Profession profession) {
            setVillagerData(this, "profession", VEntityKinds.key(VEntityKinds.notNull(profession, "Profession")));
        }

        @Override
        default Villager.Type getVillagerType() {
            return villagerType(this);
        }

        @Override
        default void setVillagerType(Villager.Type type) {
            setVillagerData(this, "type", VEntityKinds.key(VEntityKinds.notNull(type, "Type")));
        }

        @Override
        default boolean isConverting() {
            return integer(this, "ConversionTime", -1) > -1;
        }

        @Override
        default int getConversionTime() {
            if (!isConverting()) {
                throw VEntity.answer("The entity is not converting");
            }
            return integer(this, "ConversionTime", -1);
        }

        @Override
        default void setConversionTime(int ticks) {
            merge(this, "ConversionTime", ticks < 0 ? -1 : ticks);
        }

        /** Sets the conversion time; the data merge sends no entity effect. */
        @Override
        default void setConversionTime(int ticks, boolean broadcastEntityEffect) {
            setConversionTime(ticks);
        }

        @Override
        default OfflinePlayer getConversionPlayer() {
            UUID id = VEntityKinds.uuid(nbt(this).get("ConversionPlayer"));
            return id == null ? null : Bukkit.getOfflinePlayer(id);
        }

        @Override
        default void setConversionPlayer(OfflinePlayer player) {
            if (player == null) {
                VEntityKinds.noRemove(this, "ConversionPlayer", "the conversion player");
                return;
            }
            merge(this, "ConversionPlayer", VEntityKinds.uuidNbt(player.getUniqueId()));
        }
    }

    /** Zombified piglins do not convert (as on Paper, the conversion time is not supported). */
    public interface KPigZombie extends PigZombie, KZombie {
        @Override
        default boolean isConverting() {
            return false;
        }

        @Override
        default int getConversionTime() {
            throw new UnsupportedOperationException("Not supported by this entity.");
        }

        @Override
        default void setConversionTime(int ticks) {
            throw new UnsupportedOperationException("Not supported by this entity.");
        }
    }

    public interface KAbstractSkeleton extends AbstractSkeleton {
        @Override
        default Skeleton.SkeletonType getSkeletonType() {
            return switch (getType()) {
                case WITHER_SKELETON -> Skeleton.SkeletonType.WITHER;
                case STRAY -> Skeleton.SkeletonType.STRAY;
                case BOGGED -> Skeleton.SkeletonType.BOGGED;
                case PARCHED -> Skeleton.SkeletonType.PARCHED;
                default -> Skeleton.SkeletonType.NORMAL;
            };
        }
    }

    public interface KSkeleton extends Skeleton {
        @Override
        default boolean isConverting() {
            return integer(this, "StrayConversionTime", -1) > -1;
        }

        @Override
        default int getConversionTime() {
            if (!isConverting()) {
                throw VEntity.answer("The entity is not converting");
            }
            return integer(this, "StrayConversionTime", -1);
        }

        @Override
        default void setConversionTime(int ticks) {
            merge(this, "StrayConversionTime", ticks < 0 ? -1 : ticks);
        }
    }

    public interface KSheep extends Sheep {
        @Override
        default boolean isSheared() {
            return bool(this, "Sheared");
        }

        @Override
        default void setSheared(boolean sheared) {
            merge(this, "Sheared", b(sheared));
        }
    }

    public interface KBogged extends Bogged {
        @Override
        default boolean isSheared() {
            return bool(this, "sheared");
        }

        @Override
        default void setSheared(boolean sheared) {
            merge(this, "sheared", b(sheared));
        }
    }

    // ----- Foxes, bees, pandas and other animals

    static List<UUID> trusted(Entity e) {
        List<UUID> out = new ArrayList<>();
        if (nbt(e).get("Trusted") instanceof List<?> l) {
            for (Object o : l) {
                UUID id = VEntityKinds.uuid(o);
                if (id != null) {
                    out.add(id);
                }
            }
        }
        return out;
    }

    static void setTrusted(Entity e, List<UUID> ids) {
        List<Object> l = new ArrayList<>();
        for (UUID id : ids) {
            l.add(VEntityKinds.uuidNbt(id));
        }
        merge(e, "Trusted", l);
    }

    public interface KFox extends Fox {
        @Override
        default Fox.Type getFoxType() {
            Fox.Type t = VEntityKinds.named(Fox.Type.class, nbt(this).get("Type"));
            return t == null ? Fox.Type.RED : t;
        }

        @Override
        default void setFoxType(Fox.Type type) {
            merge(this, "Type", VEntityKinds.name(VEntityKinds.notNull(type, "Type")));
        }

        @Override
        default boolean isCrouching() {
            return bool(this, "Crouching");
        }

        @Override
        default void setCrouching(boolean crouching) {
            merge(this, "Crouching", b(crouching));
        }

        @Override
        default void setSleeping(boolean sleeping) {
            merge(this, "Sleeping", b(sleeping));
        }

        @Override
        default AnimalTamer getFirstTrustedPlayer() {
            List<UUID> t = trusted(this);
            return t.isEmpty() ? null : Bukkit.getOfflinePlayer(t.get(0));
        }

        @Override
        default void setFirstTrustedPlayer(AnimalTamer player) {
            List<UUID> t = trusted(this);
            if (player == null) {
                if (t.size() > 1) {
                    throw new IllegalStateException("Must remove the second trusted player first");
                }
                t.clear();
            } else if (t.isEmpty()) {
                t.add(player.getUniqueId());
            } else {
                t.set(0, player.getUniqueId());
            }
            setTrusted(this, t);
        }

        @Override
        default AnimalTamer getSecondTrustedPlayer() {
            List<UUID> t = trusted(this);
            return t.size() < 2 ? null : Bukkit.getOfflinePlayer(t.get(1));
        }

        @Override
        default void setSecondTrustedPlayer(AnimalTamer player) {
            List<UUID> t = trusted(this);
            if (player != null && t.isEmpty()) {
                throw new IllegalStateException("Must set the first trusted player first");
            }
            List<UUID> out = new ArrayList<>(t.subList(0, Math.min(1, t.size())));
            if (player != null) {
                out.add(player.getUniqueId());
            }
            setTrusted(this, out);
        }
    }

    public interface KBee extends Bee {
        @Override
        default Location getHive() {
            return VEntityKinds.pos(this, nbt(this).get("hive_pos"));
        }

        @Override
        default void setHive(Location at) {
            setPos(this, "hive_pos", at, "a bee's hive");
        }

        @Override
        default Location getFlower() {
            return VEntityKinds.pos(this, nbt(this).get("flower_pos"));
        }

        @Override
        default void setFlower(Location at) {
            setPos(this, "flower_pos", at, "a bee's flower");
        }

        @Override
        default boolean hasNectar() {
            return bool(this, "HasNectar");
        }

        @Override
        default void setHasNectar(boolean nectar) {
            merge(this, "HasNectar", b(nectar));
        }

        @Override
        default boolean hasStung() {
            return bool(this, "HasStung");
        }

        @Override
        default void setHasStung(boolean stung) {
            merge(this, "HasStung", b(stung));
        }

        @Override
        default int getCannotEnterHiveTicks() {
            return integer(this, "CannotEnterHiveTicks", 0);
        }

        @Override
        default void setCannotEnterHiveTicks(int ticks) {
            merge(this, "CannotEnterHiveTicks", ticks);
        }

        @Override
        default int getCropsGrownSincePollination() {
            return integer(this, "CropsGrownSincePollination", 0);
        }

        @Override
        default void setCropsGrownSincePollination(int crops) {
            merge(this, "CropsGrownSincePollination", crops);
        }

        @Override
        default int getTicksSincePollination() {
            return integer(this, "TicksSincePollination", 0);
        }

        @Override
        default void setTicksSincePollination(int ticks) {
            merge(this, "TicksSincePollination", ticks);
        }
    }

    public interface KPanda extends Panda {
        @Override
        default Panda.Gene getMainGene() {
            Panda.Gene g = VEntityKinds.named(Panda.Gene.class, nbt(this).get("MainGene"));
            return g == null ? Panda.Gene.NORMAL : g;
        }

        @Override
        default void setMainGene(Panda.Gene gene) {
            merge(this, "MainGene", VEntityKinds.name(VEntityKinds.notNull(gene, "Gene")));
        }

        @Override
        default Panda.Gene getHiddenGene() {
            Panda.Gene g = VEntityKinds.named(Panda.Gene.class, nbt(this).get("HiddenGene"));
            return g == null ? Panda.Gene.NORMAL : g;
        }

        @Override
        default void setHiddenGene(Panda.Gene gene) {
            merge(this, "HiddenGene", VEntityKinds.name(VEntityKinds.notNull(gene, "Gene")));
        }

        /** The gene that shows: a recessive main gene only when both genes are it. */
        @Override
        default Panda.Gene getCombinedGene() {
            Panda.Gene main = getMainGene();
            return main.isRecessive() && main != getHiddenGene() ? Panda.Gene.NORMAL : main;
        }
    }

    public interface KRabbit extends Rabbit {
        @Override
        default Rabbit.Type getRabbitType() {
            int id = integer(this, "RabbitType", 0);
            return id == 99 ? Rabbit.Type.THE_KILLER_BUNNY : byId(Rabbit.Type.values(), id, Rabbit.Type.BROWN);
        }

        @Override
        default void setRabbitType(Rabbit.Type type) {
            VEntityKinds.notNull(type, "Type");
            merge(this, "RabbitType", type == Rabbit.Type.THE_KILLER_BUNNY ? 99 : type.ordinal());
        }

        @Override
        default int getMoreCarrotTicks() {
            return integer(this, "MoreCarrotTicks", 0);
        }

        @Override
        default void setMoreCarrotTicks(int ticks) {
            merge(this, "MoreCarrotTicks", ticks);
        }
    }

    public interface KParrot extends Parrot {
        @Override
        default Parrot.Variant getVariant() {
            return byId(Parrot.Variant.values(), nbt(this).get("Variant"), Parrot.Variant.RED);
        }

        @Override
        default void setVariant(Parrot.Variant v) {
            merge(this, "Variant", VEntityKinds.notNull(v, "Variant").ordinal());
        }
    }

    public interface KAxolotl extends Axolotl {
        @Override
        default Axolotl.Variant getVariant() {
            return byId(Axolotl.Variant.values(), nbt(this).get("Variant"), Axolotl.Variant.LUCY);
        }

        @Override
        default void setVariant(Axolotl.Variant v) {
            merge(this, "Variant", VEntityKinds.notNull(v, "Variant").ordinal());
        }
    }

    public interface KGoat extends Goat {
        @Override
        default boolean hasLeftHorn() {
            return VEntityKinds.bool(this, "HasLeftHorn", true);
        }

        @Override
        default void setLeftHorn(boolean horn) {
            merge(this, "HasLeftHorn", b(horn));
        }

        @Override
        default boolean hasRightHorn() {
            return VEntityKinds.bool(this, "HasRightHorn", true);
        }

        @Override
        default void setRightHorn(boolean horn) {
            merge(this, "HasRightHorn", b(horn));
        }

        @Override
        default boolean isScreaming() {
            return bool(this, "IsScreamingGoat");
        }

        @Override
        default void setScreaming(boolean screaming) {
            merge(this, "IsScreamingGoat", b(screaming));
        }
    }

    public interface KTurtle extends Turtle {
        @Override
        default Location getHome() {
            return VEntityKinds.pos(this, nbt(this).get("home_pos"));
        }

        @Override
        default void setHome(Location at) {
            setPos(this, "home_pos", VEntityKinds.notNull(at, "Home"), "a turtle's home");
        }

        @Override
        default boolean hasEgg() {
            return bool(this, "has_egg");
        }

        @Override
        default void setHasEgg(boolean egg) {
            merge(this, "has_egg", b(egg));
        }
    }

    public interface KDolphin extends Dolphin {
        @Override
        default int getMoistness() {
            return integer(this, "Moistness", 2400);
        }

        @Override
        default void setMoistness(int moistness) {
            merge(this, "Moistness", moistness);
        }

        @Override
        default boolean hasFish() {
            return bool(this, "GotFish");
        }

        @Override
        default void setHasFish(boolean fish) {
            merge(this, "GotFish", b(fish));
        }
    }

    public interface KPufferFish extends PufferFish {
        @Override
        default int getPuffState() {
            return integer(this, "PuffState", 0);
        }

        @Override
        default void setPuffState(int state) {
            if (state < 0 || state > 2) {
                throw new IllegalArgumentException("Puff state must be between 0 and 2");
            }
            merge(this, "PuffState", state);
        }
    }

    /** A tropical fish's packed variant: size, pattern, body color, pattern color (a byte each). */
    static int fishVariant(Entity e) {
        return integer(e, "Variant", 0);
    }

    public interface KTropicalFish extends TropicalFish {
        @Override
        default DyeColor getPatternColor() {
            return dye(fishVariant(this) >>> 24 & 0xff, DyeColor.WHITE);
        }

        @Override
        default void setPatternColor(DyeColor color) {
            merge(
                    this,
                    "Variant",
                    fishVariant(this) & 0x00ffffff
                            | VEntityKinds.notNull(color, "Color").ordinal() << 24);
        }

        @Override
        default DyeColor getBodyColor() {
            return dye(fishVariant(this) >> 16 & 0xff, DyeColor.WHITE);
        }

        @Override
        default void setBodyColor(DyeColor color) {
            merge(
                    this,
                    "Variant",
                    fishVariant(this) & 0xff00ffff
                            | VEntityKinds.notNull(color, "Color").ordinal() << 16);
        }

        @Override
        default TropicalFish.Pattern getPattern() {
            int v = fishVariant(this);
            return byId(TropicalFish.Pattern.values(), (v & 0xff) * 6 + (v >> 8 & 0xff), TropicalFish.Pattern.KOB);
        }

        @Override
        default void setPattern(TropicalFish.Pattern pattern) {
            int p = VEntityKinds.notNull(pattern, "Pattern").ordinal();
            merge(this, "Variant", fishVariant(this) & 0xffff0000 | (p % 6) << 8 | p / 6);
        }
    }

    // ----- Mooshrooms

    static List<SuspiciousEffectEntry> stew(Entity e) {
        List<SuspiciousEffectEntry> out = new ArrayList<>();
        if (nbt(e).get("stew_effects") instanceof List<?> l) {
            for (Object o : l) {
                if (o instanceof Map<?, ?> m) {
                    PotionEffectType t = VEntityKinds.registry(RegistryKey.MOB_EFFECT, m.get("id"));
                    if (t != null) {
                        out.add(SuspiciousEffectEntry.create(
                                t, m.get("duration") instanceof Number d ? d.intValue() : 160));
                    }
                }
            }
        }
        return out;
    }

    static void setStew(Entity e, List<SuspiciousEffectEntry> entries) {
        List<Object> l = new ArrayList<>();
        for (SuspiciousEffectEntry s : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", VEntityKinds.key(s.effect()));
            m.put("duration", s.duration());
            l.add(m);
        }
        merge(e, "stew_effects", l);
    }

    public interface KMushroomCow extends MushroomCow {
        @Override
        default MushroomCow.Variant getVariant() {
            MushroomCow.Variant v =
                    VEntityKinds.named(MushroomCow.Variant.class, nbt(this).get("Type"));
            return v == null ? MushroomCow.Variant.RED : v;
        }

        @Override
        default void setVariant(MushroomCow.Variant v) {
            merge(this, "Type", VEntityKinds.name(VEntityKinds.notNull(v, "Variant")));
        }

        @Override
        default List<SuspiciousEffectEntry> getStewEffects() {
            return stew(this);
        }

        @Override
        default void setStewEffects(List<SuspiciousEffectEntry> effects) {
            setStew(this, effects == null ? List.of() : effects);
        }

        @Override
        default boolean hasEffectsForNextStew() {
            return !stew(this).isEmpty();
        }

        @Override
        default List<PotionEffect> getEffectsForNextStew() {
            List<PotionEffect> out = new ArrayList<>();
            for (SuspiciousEffectEntry s : stew(this)) {
                out.add(new PotionEffect(s.effect(), s.duration(), 0));
            }
            return out;
        }

        @Override
        default boolean addEffectToNextStew(PotionEffect effect, boolean overwrite) {
            VEntityKinds.notNull(effect, "Effect");
            return addEffectToNextStew(SuspiciousEffectEntry.create(effect.getType(), effect.getDuration()), overwrite);
        }

        @Override
        default boolean addEffectToNextStew(SuspiciousEffectEntry entry, boolean overwrite) {
            VEntityKinds.notNull(entry, "Effect");
            List<SuspiciousEffectEntry> all = stew(this);
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).effect().equals(entry.effect())) {
                    if (!overwrite) {
                        return false;
                    }
                    all.set(i, entry);
                    setStew(this, all);
                    return true;
                }
            }
            all.add(entry);
            setStew(this, all);
            return true;
        }

        @Override
        default boolean removeEffectFromNextStew(PotionEffectType type) {
            List<SuspiciousEffectEntry> all = stew(this);
            if (!all.removeIf(s -> s.effect().equals(type))) {
                return false;
            }
            setStew(this, all);
            return true;
        }

        @Override
        default boolean hasEffectForNextStew(PotionEffectType type) {
            return stew(this).stream().anyMatch(s -> s.effect().equals(type));
        }

        @Override
        default void clearEffectsForNextStew() {
            setStew(this, List.of());
        }
    }

    // ----- Golems, endermen, phantoms

    public interface KIronGolem extends IronGolem {
        @Override
        default boolean isPlayerCreated() {
            return bool(this, "PlayerCreated");
        }

        @Override
        default void setPlayerCreated(boolean created) {
            merge(this, "PlayerCreated", b(created));
        }
    }

    public interface KSnowman extends Snowman {
        @Override
        default boolean isDerp() {
            return !VEntityKinds.bool(this, "Pumpkin", true);
        }

        @Override
        default void setDerp(boolean derp) {
            merge(this, "Pumpkin", b(!derp));
        }
    }

    public interface KEnderman extends Enderman {
        @Override
        default BlockData getCarriedBlock() {
            return VEntityKinds.blockData(nbt(this).get("carriedBlockState"));
        }

        @Override
        default void setCarriedBlock(BlockData block) {
            if (block == null || block.getMaterial().isAir()) {
                VEntityKinds.noRemove(this, "carriedBlockState", "an enderman's carried block");
                return;
            }
            merge(this, "carriedBlockState", VEntityKinds.blockDataNbt(block));
        }
    }

    public interface KEndermite extends Endermite {
        @Override
        default int getLifetimeTicks() {
            return integer(this, "Lifetime", 0);
        }

        @Override
        default void setLifetimeTicks(int ticks) {
            merge(this, "Lifetime", ticks);
        }
    }

    public interface KPhantom extends Phantom {
        @Override
        default Location getAnchorLocation() {
            return VEntityKinds.pos(this, nbt(this).get("anchor_pos"));
        }

        @Override
        default void setAnchorLocation(Location at) {
            setPos(this, "anchor_pos", VEntityKinds.notNull(at, "Anchor"), "a phantom's anchor");
        }
    }

    // ----- Piglins and hoglins

    public interface KPiglinAbstract extends PiglinAbstract {
        @Override
        default boolean isImmuneToZombification() {
            return bool(this, "IsImmuneToZombification");
        }

        @Override
        default void setImmuneToZombification(boolean immune) {
            merge(this, "IsImmuneToZombification", b(immune));
        }
    }

    public interface KPiglin extends Piglin {
        @Override
        default boolean isAbleToHunt() {
            return !bool(this, "CannotHunt");
        }

        @Override
        default void setIsAbleToHunt(boolean flag) {
            merge(this, "CannotHunt", b(!flag));
        }
    }

    public interface KHoglin extends Hoglin {
        @Override
        default boolean isImmuneToZombification() {
            return bool(this, "IsImmuneToZombification");
        }

        @Override
        default void setImmuneToZombification(boolean immune) {
            merge(this, "IsImmuneToZombification", b(immune));
        }

        @Override
        default boolean isAbleToBeHunted() {
            return !bool(this, "CannotBeHunted");
        }

        @Override
        default void setIsAbleToBeHunted(boolean flag) {
            merge(this, "CannotBeHunted", b(!flag));
        }
    }

    // ----- Raiders and other monsters

    public interface KRaider extends Raider {
        /** The raid of the raider's {@code RaidId}, null without one. */
        @Override
        default org.bukkit.Raid getRaid() {
            int id = integer(this, "RaidId", -1);
            return id < 0 || !(getWorld() instanceof VWorld world) ? null : VRaid.byId(world, id);
        }

        @Override
        default void setRaid(org.bukkit.Raid raid) {
            throw new UnsupportedOperationException("Raider.setRaid is not supported by this server");
        }

        @Override
        default boolean isPatrolLeader() {
            return bool(this, "PatrolLeader");
        }

        @Override
        default void setPatrolLeader(boolean leader) {
            merge(this, "PatrolLeader", b(leader));
        }

        @Override
        default boolean isCanJoinRaid() {
            return bool(this, "CanJoinRaid");
        }

        @Override
        default void setCanJoinRaid(boolean join) {
            merge(this, "CanJoinRaid", b(join));
        }

        @Override
        default int getWave() {
            return integer(this, "Wave", 0);
        }

        @Override
        default void setWave(int wave) {
            if (wave < 0) {
                throw new IllegalArgumentException("Wave must not be negative");
            }
            merge(this, "Wave", wave);
        }

        @Override
        default Block getPatrolTarget() {
            Location at = VEntityKinds.pos(this, nbt(this).get("patrol_target"));
            return at == null ? null : at.getBlock();
        }

        @Override
        default void setPatrolTarget(Block block) {
            setPos(this, "patrol_target", block == null ? null : block.getLocation(), "a raider's patrol target");
        }
    }

    public interface KVindicator extends Vindicator {
        @Override
        default boolean isJohnny() {
            return bool(this, "Johnny");
        }

        @Override
        default void setJohnny(boolean johnny) {
            merge(this, "Johnny", b(johnny));
        }
    }

    public interface KRavager extends Ravager {
        @Override
        default int getAttackTicks() {
            return integer(this, "AttackTick", 0);
        }

        @Override
        default void setAttackTicks(int ticks) {
            merge(this, "AttackTick", ticks);
        }

        @Override
        default int getStunnedTicks() {
            return integer(this, "StunTick", 0);
        }

        @Override
        default void setStunnedTicks(int ticks) {
            merge(this, "StunTick", ticks);
        }

        @Override
        default int getRoarTicks() {
            return integer(this, "RoarTick", 0);
        }

        @Override
        default void setRoarTicks(int ticks) {
            merge(this, "RoarTick", ticks);
        }
    }

    public interface KShulker extends Shulker {
        @Override
        default float getPeek() {
            return integer(this, "Peek", 0) / 100f;
        }

        @Override
        default void setPeek(float peek) {
            if (peek < 0 || peek > 1) {
                throw new IllegalArgumentException("Peek must be between 0 and 1");
            }
            merge(this, "Peek", (byte) (peek * 100));
        }

        @Override
        default BlockFace getAttachedFace() {
            return byIdFace(integer(this, "AttachFace", 0));
        }

        @Override
        default void setAttachedFace(BlockFace face) {
            merge(this, "AttachFace", (byte) VEntityProjectiles.directionId(VEntityKinds.notNull(face, "Face")));
        }
    }

    static BlockFace byIdFace(int id) {
        return id >= 0 && id < 6 ? VEntityProjectiles.DIRECTIONS[id] : BlockFace.DOWN;
    }

    public interface KVex extends Vex {
        @Override
        default Location getBound() {
            return VEntityKinds.pos(this, nbt(this).get("bound_pos"));
        }

        @Override
        default void setBound(Location at) {
            setPos(this, "bound_pos", at, "a vex's bound");
        }

        @Override
        default boolean hasLimitedLifetime() {
            return nbt(this).containsKey("life_ticks");
        }

        @Override
        default int getLimitedLifetimeTicks() {
            return integer(this, "life_ticks", 0);
        }

        @Override
        default void setLimitedLifetimeTicks(int ticks) {
            merge(this, "life_ticks", ticks);
        }

        @Override
        default void setLifeTicks(int ticks) {
            merge(this, "life_ticks", ticks);
        }

        @Override
        default void setLimitedLifetime(boolean limited) {
            if (limited) {
                if (!hasLimitedLifetime()) {
                    merge(this, "life_ticks", 0);
                }
            } else {
                VEntityKinds.noRemove(this, "life_ticks", "a vex's limited lifetime");
            }
        }
    }

    public interface KGlowSquid extends GlowSquid {
        @Override
        default int getDarkTicksRemaining() {
            return integer(this, "DarkTicksRemaining", 0);
        }

        @Override
        default void setDarkTicksRemaining(int ticks) {
            if (ticks < 0) {
                throw new IllegalArgumentException("Dark ticks must not be negative");
            }
            merge(this, "DarkTicksRemaining", ticks);
        }
    }

    public interface KBat extends Bat {
        @Override
        default boolean isAwake() {
            return (integer(this, "BatFlags", 0) & 1) == 0;
        }

        @Override
        default void setAwake(boolean awake) {
            int flags = integer(this, "BatFlags", 0);
            merge(this, "BatFlags", (byte) (awake ? flags & ~1 : flags | 1));
        }
    }

    public interface KWither extends Wither {
        /** The wither's boss bar on the server ({@code soulshale.bossbars} 1.1). */
        @Override
        default org.bukkit.boss.BossBar getBossBar() {
            return VEntityBossBar.of(getUniqueId());
        }

        @Override
        default int getInvulnerabilityTicks() {
            return integer(this, "Invul", 0);
        }

        @Override
        default void setInvulnerabilityTicks(int ticks) {
            if (ticks < 0) {
                throw new IllegalArgumentException("Ticks must not be negative");
            }
            merge(this, "Invul", ticks);
        }

        @Override
        default int getInvulnerableTicks() {
            return getInvulnerabilityTicks();
        }

        @Override
        default void setInvulnerableTicks(int ticks) {
            setInvulnerabilityTicks(ticks);
        }

        /** Charged (armored): at half health or below. */
        @Override
        default boolean isCharged() {
            return getHealth() <= getMaxHealth() / 2;
        }
    }

    public interface KGhast extends Ghast {
        @Override
        default int getExplosionPower() {
            return integer(this, "ExplosionPower", 1);
        }

        @Override
        default void setExplosionPower(int power) {
            if (power < 0 || power > 127) {
                throw new IllegalArgumentException("Explosion power must be between 0 and 127");
            }
            merge(this, "ExplosionPower", (byte) power);
        }
    }

    public interface KAllay extends Allay {
        @Override
        default long getDuplicationCooldown() {
            return VEntityKinds.longOf(this, "DuplicationCooldown", 0);
        }

        @Override
        default void setDuplicationCooldown(long ticks) {
            merge(this, "DuplicationCooldown", ticks);
        }

        @Override
        default void resetDuplicationCooldown() {
            merge(this, "DuplicationCooldown", 6000L);
        }
    }

    public interface KArmadillo extends Armadillo {
        @Override
        default Armadillo.State getState() {
            Armadillo.State s =
                    VEntityKinds.named(Armadillo.State.class, nbt(this).get("state"));
            return s == null ? Armadillo.State.IDLE : s;
        }
    }

    public interface KCreaking extends Creaking {
        @Override
        default Location getHome() {
            return VEntityKinds.pos(this, nbt(this).get("home_pos"));
        }
    }

    public interface KOcelot extends Ocelot {
        @Override
        default boolean isTrusting() {
            return bool(this, "Trusting");
        }

        @Override
        default void setTrusting(boolean trusting) {
            merge(this, "Trusting", b(trusting));
        }
    }
}
