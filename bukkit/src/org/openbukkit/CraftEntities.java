// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.Map;
import org.bukkit.entity.EntityType;

/**
 * NMS mode: the CraftBukkit class hierarchy of the entities, as on Paper. The hierarchy's inner
 * classes ({@code CraftMob}, {@code CraftMonster}, {@code CraftAnimals}, {@code AbstractProjectile},
 * ...) are written out in {@code org.bukkit.craftbukkit.entity}, each with its covariant
 * {@code getHandle()}; an entity type's own class ({@code CraftZombie} for a {@code Zombie}) is
 * generated ({@link Impl}) as a subclass of its parent there, or of the written-out class of its
 * own name where that class is a parent too ({@code CraftHusk extends CraftZombie}). So plugins'
 * casts ({@code (CraftMob) zombie}), {@code instanceof} checks and {@code getHandle()} calls of
 * any level resolve. Without NMS mode entities are none of these classes.
 */
public final class CraftEntities {
    private CraftEntities() {}

    private static final String PACKAGE = "org.bukkit.craftbukkit.entity.";

    /** The API interfaces whose CraftBukkit class has another name than {@code Craft<interface>}. */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("StorageMinecart", "CraftMinecartChest"),
            Map.entry("CommandMinecart", "CraftMinecartCommand"),
            Map.entry("HopperMinecart", "CraftMinecartHopper"),
            Map.entry("PoweredMinecart", "CraftMinecartFurnace"),
            Map.entry("SpawnerMinecart", "CraftMinecartMobSpawner"),
            Map.entry("RideableMinecart", "CraftMinecartRideable"),
            Map.entry("ExplosiveMinecart", "CraftMinecartTNT"),
            Map.entry("LeashHitch", "CraftLeash"),
            Map.entry("LingeringPotion", "CraftThrownLingeringPotion"),
            Map.entry("SplashPotion", "CraftThrownSplashPotion"),
            Map.entry("ZombieVillager", "CraftVillagerZombie"));

    /**
     * The parent class of each entity type's class (by the name without {@code Craft}) where it is
     * neither {@code CraftEntity} nor {@code CraftLivingEntity}.
     */
    private static final Map<String, String> PARENT = Map.ofEntries(
            Map.entry("AcaciaBoat", "CraftBoat"),
            Map.entry("AcaciaChestBoat", "CraftChestBoat"),
            Map.entry("Allay", "CraftCreature"),
            Map.entry("Armadillo", "CraftAnimals"),
            Map.entry("Arrow", "CraftAbstractArrow"),
            Map.entry("Axolotl", "CraftAnimals"),
            Map.entry("BambooChestRaft", "CraftChestBoat"),
            Map.entry("BambooRaft", "CraftBoat"),
            Map.entry("Bat", "CraftAmbient"),
            Map.entry("Bee", "CraftAnimals"),
            Map.entry("BirchBoat", "CraftBoat"),
            Map.entry("BirchChestBoat", "CraftChestBoat"),
            Map.entry("Blaze", "CraftMonster"),
            Map.entry("Bogged", "CraftAbstractSkeleton"),
            Map.entry("Breeze", "CraftMonster"),
            Map.entry("BreezeWindCharge", "CraftAbstractWindCharge"),
            Map.entry("CamelHusk", "CraftCamel"),
            Map.entry("Cat", "CraftTameableAnimal"),
            Map.entry("CaveSpider", "CraftSpider"),
            Map.entry("CherryBoat", "CraftBoat"),
            Map.entry("CherryChestBoat", "CraftChestBoat"),
            Map.entry("Chicken", "CraftAnimals"),
            Map.entry("Cod", "CraftFish"),
            Map.entry("CopperGolem", "CraftGolem"),
            Map.entry("Cow", "CraftAbstractCow"),
            Map.entry("Creaking", "CraftMonster"),
            Map.entry("Creeper", "CraftMonster"),
            Map.entry("Cushion", "CraftBlockAttachedEntity"),
            Map.entry("DarkOakBoat", "CraftBoat"),
            Map.entry("DarkOakChestBoat", "CraftChestBoat"),
            Map.entry("Dolphin", "CraftAgeable"),
            Map.entry("Donkey", "CraftChestedHorse"),
            Map.entry("DragonFireball", "CraftFireball"),
            Map.entry("Drowned", "CraftZombie"),
            Map.entry("Egg", "CraftThrowableProjectile"),
            Map.entry("ElderGuardian", "CraftGuardian"),
            Map.entry("EnderDragon", "CraftMob"),
            Map.entry("EnderDragonPart", "CraftComplexPart"),
            Map.entry("EnderPearl", "CraftThrowableProjectile"),
            Map.entry("Enderman", "CraftMonster"),
            Map.entry("Endermite", "CraftMonster"),
            Map.entry("Evoker", "CraftSpellcaster"),
            Map.entry("Firework", "CraftProjectile"),
            Map.entry("FishHook", "CraftProjectile"),
            Map.entry("Fox", "CraftAnimals"),
            Map.entry("Frog", "CraftAnimals"),
            Map.entry("Ghast", "CraftMob"),
            Map.entry("Giant", "CraftMonster"),
            Map.entry("GlowItemFrame", "CraftItemFrame"),
            Map.entry("GlowSquid", "CraftSquid"),
            Map.entry("Goat", "CraftAnimals"),
            Map.entry("HappyGhast", "CraftAnimals"),
            Map.entry("Hoglin", "CraftAnimals"),
            Map.entry("Horse", "CraftAbstractHorse"),
            Map.entry("Husk", "CraftZombie"),
            Map.entry("Illusioner", "CraftSpellcaster"),
            Map.entry("IronGolem", "CraftGolem"),
            Map.entry("JungleBoat", "CraftBoat"),
            Map.entry("JungleChestBoat", "CraftChestBoat"),
            Map.entry("LargeFireball", "CraftSizedFireball"),
            Map.entry("Leash", "CraftBlockAttachedEntity"),
            Map.entry("LlamaSpit", "AbstractProjectile"),
            Map.entry("MagmaCube", "CraftAbstractCubeMob"),
            Map.entry("MangroveBoat", "CraftBoat"),
            Map.entry("MangroveChestBoat", "CraftChestBoat"),
            Map.entry("MinecartChest", "CraftMinecartContainer"),
            Map.entry("MinecartCommand", "CraftMinecart"),
            Map.entry("MinecartFurnace", "CraftMinecart"),
            Map.entry("MinecartHopper", "CraftMinecartContainer"),
            Map.entry("MinecartMobSpawner", "CraftMinecart"),
            Map.entry("MinecartRideable", "CraftMinecart"),
            Map.entry("MinecartTNT", "CraftMinecart"),
            Map.entry("Mule", "CraftChestedHorse"),
            Map.entry("MushroomCow", "CraftAbstractCow"),
            Map.entry("Nautilus", "CraftAbstractNautilus"),
            Map.entry("OakBoat", "CraftBoat"),
            Map.entry("OakChestBoat", "CraftChestBoat"),
            Map.entry("Ocelot", "CraftAnimals"),
            Map.entry("Painting", "CraftHanging"),
            Map.entry("PaleOakBoat", "CraftBoat"),
            Map.entry("PaleOakChestBoat", "CraftChestBoat"),
            Map.entry("Panda", "CraftAnimals"),
            Map.entry("Parched", "CraftAbstractSkeleton"),
            Map.entry("Parrot", "CraftTameableAnimal"),
            Map.entry("Phantom", "CraftMob"),
            Map.entry("Pig", "CraftAnimals"),
            Map.entry("PigZombie", "CraftZombie"),
            Map.entry("Piglin", "CraftPiglinAbstract"),
            Map.entry("PiglinBrute", "CraftPiglinAbstract"),
            Map.entry("Pillager", "CraftIllager"),
            Map.entry("PolarBear", "CraftAnimals"),
            Map.entry("PoplarBoat", "CraftBoat"),
            Map.entry("PoplarChestBoat", "CraftChestBoat"),
            Map.entry("PufferFish", "CraftFish"),
            Map.entry("Rabbit", "CraftAnimals"),
            Map.entry("Ravager", "CraftRaider"),
            Map.entry("Salmon", "CraftFish"),
            Map.entry("Sheep", "CraftAnimals"),
            Map.entry("Shulker", "CraftGolem"),
            Map.entry("ShulkerBullet", "AbstractProjectile"),
            Map.entry("Silverfish", "CraftMonster"),
            Map.entry("Skeleton", "CraftAbstractSkeleton"),
            Map.entry("SkeletonHorse", "CraftAbstractHorse"),
            Map.entry("Slime", "CraftAbstractCubeMob"),
            Map.entry("SmallFireball", "CraftSizedFireball"),
            Map.entry("Sniffer", "CraftAnimals"),
            Map.entry("Snowball", "CraftThrowableProjectile"),
            Map.entry("Snowman", "CraftGolem"),
            Map.entry("SpectralArrow", "CraftAbstractArrow"),
            Map.entry("SpruceBoat", "CraftBoat"),
            Map.entry("SpruceChestBoat", "CraftChestBoat"),
            Map.entry("Stray", "CraftAbstractSkeleton"),
            Map.entry("Strider", "CraftAnimals"),
            Map.entry("SulfurCube", "CraftAbstractCubeMob"),
            Map.entry("Tadpole", "CraftFish"),
            Map.entry("ThrownExpBottle", "CraftThrowableProjectile"),
            Map.entry("ThrownLingeringPotion", "CraftThrownPotion"),
            Map.entry("ThrownSplashPotion", "CraftThrownPotion"),
            Map.entry("TraderLlama", "CraftLlama"),
            Map.entry("Trident", "CraftAbstractArrow"),
            Map.entry("TropicalFish", "CraftFish"),
            Map.entry("Turtle", "CraftAnimals"),
            Map.entry("Vex", "CraftMonster"),
            Map.entry("Villager", "CraftAbstractVillager"),
            Map.entry("VillagerZombie", "CraftZombie"),
            Map.entry("Vindicator", "CraftIllager"),
            Map.entry("WanderingTrader", "CraftAbstractVillager"),
            Map.entry("Warden", "CraftMonster"),
            Map.entry("WindCharge", "CraftAbstractWindCharge"),
            Map.entry("Witch", "CraftRaider"),
            Map.entry("Wither", "CraftMonster"),
            Map.entry("WitherSkeleton", "CraftAbstractSkeleton"),
            Map.entry("WitherSkull", "CraftFireball"),
            Map.entry("Wolf", "CraftTameableAnimal"),
            Map.entry("Zoglin", "CraftMonster"),
            Map.entry("ZombieHorse", "CraftAbstractHorse"),
            Map.entry("ZombieNautilus", "CraftAbstractNautilus"));

    /** The CraftBukkit name of the class of an entity API interface's entities ({@code org.bukkit.craftbukkit.entity.CraftItem}). */
    static String craftName(Class<?> api) {
        String simple = api.getSimpleName();
        return PACKAGE + RENAMED.getOrDefault(simple, "Craft" + simple);
    }

    /** Whether the layer has a written-out class of this name (no generated class may take it). */
    static boolean written(String name) {
        return CraftEntities.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null;
    }

    /** The parents named in the table without a written-out class (the self test wants none). */
    static java.util.List<String> unwritten() {
        return PARENT.values().stream()
                .distinct()
                .filter(p -> !written(PACKAGE + p))
                .toList();
    }

    /** The class the class of an entity API interface's entities extends in NMS mode. */
    @SuppressWarnings("unchecked")
    static Class<? extends VEntity> base(Class<?> api) {
        String own = craftName(api);
        String parent = PARENT.get(own.substring(PACKAGE.length() + "Craft".length()));
        for (String name : new String[] {own, parent == null ? null : PACKAGE + parent}) {
            if (name == null || !written(name)) {
                continue;
            }
            try {
                Class<?> c = Class.forName(name, false, CraftEntities.class.getClassLoader());
                if (VEntity.class.isAssignableFrom(c)) {
                    return (Class<? extends VEntity>) c;
                }
            } catch (ClassNotFoundException e) {
                // the next candidate
            }
        }
        return org.bukkit.entity.LivingEntity.class.isAssignableFrom(api)
                ? org.bukkit.craftbukkit.entity.CraftLivingEntity.class
                : VEntity.class;
    }

    /**
     * NMS mode: the generated class of a CraftBukkit entity class name that a plugin refers to
     * before the first entity of its type exists ({@code instanceof CraftArmorStand}); null for
     * other names.
     */
    static Class<?> generated(String name) {
        if (!NmsMode.running() || !name.startsWith(PACKAGE) || name.indexOf('$') >= 0) {
            return null;
        }
        for (EntityType t : EntityType.values()) {
            Class<?> api = t.getEntityClass();
            if (t == EntityType.UNKNOWN || api == null || !api.isInterface() || !name.equals(craftName(api))) {
                continue;
            }
            try {
                VEntity.typed(t);
                return Class.forName(name, false, CraftEntities.class.getClassLoader());
            } catch (ClassNotFoundException | RuntimeException e) {
                return null;
            }
        }
        return null;
    }
}
