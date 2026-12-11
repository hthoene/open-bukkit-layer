// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/** An entity of a world as a Bukkit {@link Entity}: a wrapper around its UUID. */
public abstract class VEntity extends org.bukkit.craftbukkit.entity.CraftEntity implements Entity, VEntityMore {
    private static final MethodHandle NEW = Impl.constructor(VEntity.class, VWorld.class, UUID.class);

    protected VWorld world;
    protected final UUID uuid;
    // The position of the last successful getLocation (one call into the layer at a time).
    private World lastWorld;
    private double lastX;
    private double lastY;
    private double lastZ;
    private float lastYaw;
    private float lastPitch;
    private long lastEpoch = -1;
    /** Whether threads outside the layer's callbacks read the position ({@link OffThreadReads}). */
    volatile boolean readElsewhere;
    /** The position for those threads, refreshed every tick while they read it; null before the first refresh. */
    volatile Location published;

    protected VEntity(VWorld world, UUID uuid) {
        this.world = world;
        this.uuid = uuid;
    }

    static Entity create(VWorld world, UUID uuid) {
        Entity npc = Npcs.facade(uuid);
        if (npc != null) {
            return npc;
        }
        try {
            return (VEntity) NEW.invokeExact(world, uuid);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    private static final java.util.Map<EntityType, MethodHandle> TYPED = new java.util.concurrent.ConcurrentHashMap<>();
    /** Its type when known without asking the server (an entity that is not in its world yet). */
    private EntityType knownType;

    /**
     * An entity whose type is known: an instance of the type's API interface (a zombie is a
     * {@code Zombie}), so plugins' {@code instanceof} checks work; what the layer does not
     * implement of that interface throws.
     */
    static Entity create(VWorld world, UUID uuid, EntityType type) {
        Entity npc = Npcs.facade(uuid);
        if (npc != null) {
            return npc;
        }
        if (type == null
                || type == EntityType.UNKNOWN
                || type == EntityType.PLAYER
                || type.getEntityClass() == null
                || !type.getEntityClass().isInterface()) {
            return create(world, uuid);
        }
        MethodHandle h = typed(type);
        try {
            VEntity e = (VEntity) h.invokeExact(world, uuid);
            e.knownType = type;
            return e;
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** The constructor of the class of a type's entities, generated once. */
    private static MethodHandle typed(EntityType type) {
        return TYPED.computeIfAbsent(type, t -> {
            try {
                // NMS mode: living entities are CraftLivingEntity too (plugins cast to it).
                Class<? extends VEntity> base =
                        NmsMode.running() && org.bukkit.entity.LivingEntity.class.isAssignableFrom(t.getEntityClass())
                                ? org.bukkit.craftbukkit.entity.CraftLivingEntity.class
                                : VEntity.class;
                Class<? extends VEntity> c = Impl.of(base, VEntityKinds.interfaces(t));
                return java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup())
                        .findConstructor(
                                c, java.lang.invoke.MethodType.methodType(void.class, VWorld.class, UUID.class))
                        .asType(java.lang.invoke.MethodType.methodType(VEntity.class, VWorld.class, UUID.class));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private static final java.util.Map<java.util.List<Object>, MethodHandle> ALSO_AS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The entity as an instance of the API interface {@code extra} too (another object of the same
     * entity, equal to it), for plugins built against an older API in which its type was one (a
     * magma cube was a {@code Slime}).
     */
    static Entity alsoAs(VEntity e, Class<?> extra) {
        EntityType type = e.knownType != null ? e.knownType : e.getType();
        MethodHandle h = ALSO_AS.computeIfAbsent(java.util.List.of(type, extra), k -> {
            try {
                Class<? extends VEntity> base = NmsMode.running()
                                && org.bukkit.entity.LivingEntity.class.isAssignableFrom(type.getEntityClass())
                        ? org.bukkit.craftbukkit.entity.CraftLivingEntity.class
                        : VEntity.class;
                java.util.List<Class<?>> interfaces =
                        new java.util.ArrayList<>(java.util.List.of(VEntityKinds.interfaces(type)));
                interfaces.add(extra);
                Class<? extends VEntity> c = Impl.of(base, interfaces.toArray(Class<?>[]::new));
                return java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup())
                        .findConstructor(
                                c, java.lang.invoke.MethodType.methodType(void.class, VWorld.class, UUID.class))
                        .asType(java.lang.invoke.MethodType.methodType(VEntity.class, VWorld.class, UUID.class));
            } catch (ReflectiveOperationException x) {
                throw new IllegalStateException(x);
            }
        });
        try {
            VEntity view = (VEntity) h.invokeExact(e.world, e.uuid);
            view.knownType = type;
            return view;
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /**
     * NMS mode: generates the classes of the entity types whose CraftBukkit name has nested
     * classes plugins use ({@code CraftCow.CraftVariant}), so that the name resolves before the
     * first such entity exists.
     */
    static void prepareCraftClasses() {
        for (EntityType t : java.util.List.of(
                EntityType.CAT, EntityType.CHICKEN, EntityType.COW, EntityType.FROG, EntityType.PIG, EntityType.WOLF)) {
            typed(t);
        }
    }

    /** The tick a spawn waiting for its world's next tick was asked in; -1 for other entities. */
    private int pendingTick = -1;

    /** An entity about to be added at a place: reads before it exists answer from here. */
    static Entity pending(VWorld world, UUID uuid, EntityType type, Location at) {
        VEntity e = (VEntity) create(world, uuid, type);
        e.knownType = type;
        e.pendingTick = Layer.server.getCurrentTick();
        e.lastWorld = at.getWorld();
        e.lastX = at.getX();
        e.lastY = at.getY();
        e.lastZ = at.getZ();
        e.lastYaw = at.getYaw();
        e.lastPitch = at.getPitch();
        return e;
    }

    /** Remembers where the entity is (from an event): reads the server cannot answer use it. */
    public void cacheLocation(Location at) {
        if (at == null || at.getWorld() == null) {
            return;
        }
        lastWorld = at.getWorld();
        lastX = at.getX();
        lastY = at.getY();
        lastZ = at.getZ();
        lastYaw = at.getYaw();
        lastPitch = at.getPitch();
    }

    private static final java.util.Map<Integer, EntityType> BY_KIND = new java.util.concurrent.ConcurrentHashMap<>();

    /** The API type of an entity type's key id ({@code EntityInfo.kind}). */
    static EntityType typeOfKind(int kind) {
        return BY_KIND.computeIfAbsent(kind, k -> {
            String name = Api.keyName(k);
            return name == null ? EntityType.UNKNOWN : typeOf(name);
        });
    }

    /** The API type of an entity type key such as {@code minecraft:zombie}. */
    static EntityType typeOf(String key) {
        NamespacedKey k = NamespacedKey.fromString(key);
        if (k == null) {
            return EntityType.UNKNOWN;
        }
        for (EntityType t : EntityType.values()) {
            if (t != EntityType.UNKNOWN && k.getKey().equals(t.name().toLowerCase(java.util.Locale.ROOT))) {
                return t;
            }
        }
        return EntityType.UNKNOWN;
    }

    protected int worldId() {
        return world.id;
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    /** CraftBukkit's type ({@code CraftPersistentDataContainer}): plugins built against it link to that descriptor. */
    @Override
    public org.bukkit.craftbukkit.persistence.CraftPersistentDataContainer getPersistentDataContainer() {
        return VEntityData.of(this);
    }

    @Override
    public int getEntityId() {
        if (networkId == 0) {
            // The id stays the entity's for its life.
            double id = prop(SoulEntities.prop.NETWORK_ID, 0);
            if (id > 0) {
                networkId = (int) id;
            } else {
                return uuid.hashCode();
            }
        }
        return networkId;
    }

    /** The network id once read; 0 before. */
    private volatile int networkId;

    // ----- Metadata (Metadatable): kept per entity UUID for the server's lifetime, as Bukkit's
    // entity metadata store does.

    private static final java.util.Map<UUID, java.util.Map<String, List<org.bukkit.metadata.MetadataValue>>> METADATA =
            new java.util.concurrent.ConcurrentHashMap<>();

    @Override
    public void setMetadata(String key, org.bukkit.metadata.MetadataValue value) {
        if (value == null) {
            throw new IllegalArgumentException("Value cannot be null");
        }
        key = String.valueOf(key);
        var owner = value.getOwningPlugin();
        if (owner == null) {
            throw new IllegalArgumentException("Plugin cannot be null");
        }
        var values = METADATA.computeIfAbsent(uuid, u -> new java.util.concurrent.ConcurrentHashMap<>())
                .computeIfAbsent(key, k -> new java.util.concurrent.CopyOnWriteArrayList<>());
        values.removeIf(v -> v.getOwningPlugin() == owner);
        values.add(value);
    }

    @Override
    public List<org.bukkit.metadata.MetadataValue> getMetadata(String key) {
        var map = METADATA.get(uuid);
        var values = map == null ? null : map.get(String.valueOf(key));
        return values == null ? List.of() : List.copyOf(values);
    }

    @Override
    public boolean hasMetadata(String key) {
        var map = METADATA.get(uuid);
        var values = map == null ? null : map.get(String.valueOf(key));
        return values != null && !values.isEmpty();
    }

    @Override
    public void removeMetadata(String key, org.bukkit.plugin.Plugin owner) {
        if (owner == null) {
            throw new IllegalArgumentException("Plugin cannot be null");
        }
        var map = METADATA.get(uuid);
        var values = map == null ? null : map.get(String.valueOf(key));
        if (values != null) {
            values.removeIf(v -> v.getOwningPlugin() == owner);
        }
    }

    @Override
    public org.bukkit.Server getServer() {
        return Layer.server;
    }

    @Override
    public World getWorld() {
        return world;
    }

    @Override
    public Location getLocation() {
        return getLocation(new Location(world, 0, 0, 0));
    }

    @Override
    public Location getLocation(Location into) {
        if (into == null) {
            return null;
        }
        if (this instanceof VPlayer player && Ctx.mine()) {
            Location to = player.pendingTeleport();
            if (to != null) {
                into.setWorld(to.getWorld());
                into.set(to.getX(), to.getY(), to.getZ());
                into.setYaw(to.getYaw());
                into.setPitch(to.getPitch());
                return into;
            }
            Location at = player.movedFrom;
            if (at != null) {
                into.setWorld(at.getWorld());
                into.set(at.getX(), at.getY(), at.getZ());
                into.setYaw(at.getYaw());
                into.setPitch(at.getPitch());
                return into;
            }
        }
        boolean mine = Ctx.mine();
        if (mine && lastEpoch == Native.epoch && lastWorld != null) {
            // Nothing could have moved it since the last read (same read epoch).
            into.setWorld(lastWorld);
            into.set(lastX, lastY, lastZ);
            into.setYaw(lastYaw);
            into.setPitch(lastPitch);
            return into;
        }
        if (!mine && this instanceof VPlayer player && OffThreadReads.location(player, into)) {
            // Another thread (a voice chat's UDP thread): where the player's world last put it.
            return into;
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulCore.Location.SIZE);
        int status = SoulEntities.location(Ctx.current(), s.uuid(uuid), out);
        if (status != SoulCore.status.OK) {
            // Outside its world's tick (e.g. PlayerQuitEvent, which the server fires after the
            // player left its world): the last position read.
            if (lastWorld == null && Ctx.asyncTask()) {
                // An async task before any read: the entity's world answers.
                return onOwner(() -> getLocation(into), into);
            }
            if (lastWorld == null) {
                Ctx.check(status, "Entity.getLocation");
            }
            into.setWorld(lastWorld);
            into.set(lastX, lastY, lastZ);
            into.setYaw(lastYaw);
            into.setPitch(lastPitch);
            return into;
        }
        VWorld w = Layer.server.world(EntityApi.worldIndex(out, SoulCore.Location.world));
        into.setWorld(w != null ? w : world);
        into.set(
                out.get(JAVA_DOUBLE, SoulCore.Location.pos + SoulCore.Vec3.x),
                out.get(JAVA_DOUBLE, SoulCore.Location.pos + SoulCore.Vec3.y),
                out.get(JAVA_DOUBLE, SoulCore.Location.pos + SoulCore.Vec3.z));
        into.setYaw(out.get(JAVA_FLOAT, SoulCore.Location.yaw));
        into.setPitch(out.get(JAVA_FLOAT, SoulCore.Location.pitch));
        if (mine) {
            // Only the thread of the layer's callback keeps the read (threads outside its lock
            // must not write the cache it relies on).
            lastWorld = into.getWorld();
            lastX = into.getX();
            lastY = into.getY();
            lastZ = into.getZ();
            lastYaw = into.getYaw();
            lastPitch = into.getPitch();
            lastEpoch = Native.epoch;
            if (readElsewhere) {
                published = into.clone();
            }
        }
        return into;
    }

    @Override
    public EntityType getType() {
        if (knownType != null) {
            return knownType;
        }
        if (Ctx.asyncTask()) {
            return onOwner(this::getType, EntityType.UNKNOWN);
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(SoulEntities.kind(Ctx.current(), s.uuid(uuid), out), "Entity.getType");
        String name = Api.keyName(out.get(JAVA_INT, 0));
        NamespacedKey key = name == null ? null : NamespacedKey.fromString(name);
        for (EntityType t : EntityType.values()) {
            if (t != EntityType.UNKNOWN
                    && key != null
                    && key.getKey().equals(t.name().toLowerCase(java.util.Locale.ROOT))) {
                return t;
            }
        }
        return EntityType.UNKNOWN;
    }

    /** The passengers last read on the world's owner, for reads from other threads. */
    private volatile List<UUID> lastPassengers = List.of();

    /**
     * The passengers. From another thread than the world's (packet listeners on Netty threads, as
     * Paper allows it) the ones last read on the world's thread: none before the first read.
     */
    @Override
    public List<Entity> getPassengers() {
        List<Entity> riders = removedRiders;
        if (riders != null) {
            return new ArrayList<>(riders);
        }
        var s = Native.scratch();
        int[] status = new int[1];
        List<UUID> ids = EntityApi.uuids(sink -> SoulEntities.passengers(Ctx.current(), s.uuid(uuid), sink), status);
        if (status[0] == SoulCore.status.WRONG_OWNER) {
            ids = lastPassengers;
        } else {
            Ctx.check(status[0], "Entity.getPassengers");
            lastPassengers = List.copyOf(ids);
        }
        List<Entity> result = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            VPlayer player = Layer.server.players.get(id);
            result.add(player != null ? player : create(world, id));
        }
        return result;
    }

    /** The online players Soulshale shows this entity to (Paper's tracker), none off the world's thread. */
    @Override
    public java.util.Set<org.bukkit.entity.Player> getTrackedBy() {
        var s = Native.scratch();
        int[] status = new int[1];
        List<UUID> ids = EntityApi.uuids(sink -> SoulEntities.viewers(Ctx.current(), s.uuid(uuid), sink), status);
        java.util.Set<org.bukkit.entity.Player> result = new java.util.HashSet<>();
        for (UUID id : ids) {
            VPlayer player = Layer.server.players.get(id);
            if (player != null && player != this) {
                result.add(player);
            }
        }
        return result;
    }

    @Override
    public boolean isEmpty() {
        return getPassengers().isEmpty();
    }

    @Override
    public boolean isValid() {
        if (VWorldGaps.Unspawned.isUnspawned(this)) {
            return false;
        }
        if (Ctx.asyncTask()) {
            return onOwner(this::isValid, false);
        }
        // Paper: false once the entity left its world (removed, died, exploded, unloaded).
        var s = Native.scratch();
        if (SoulEntities.location(Ctx.current(), s.uuid(uuid), s.alloc(SoulCore.Location.SIZE))
                != SoulCore.status.NOT_FOUND) {
            return true;
        }
        // A spawn waiting for its world's next tick is valid already, as in Paper.
        return awaitsSpawn();
    }

    /** Whether this is the handle of an entity an event announces before it enters its world. */
    boolean awaitsSpawn() {
        return pendingTick >= 0 && Layer.server.getCurrentTick() <= pendingTick + 1;
    }

    // ----- What the API interfaces of entity kinds ask often (Tameable, Projectile, Ageable,
    // Damageable). Plain public methods: a generated entity class whose interface declares them
    // uses these instead of throwing.

    private java.util.Map<String, Object> data() {
        if (Layer.server.players.containsKey(uuid)) {
            return java.util.Map.of();
        }
        return VEntityKinds.nbt(this);
    }

    private static UUID uuidOf(Object o) {
        if (o instanceof int[] a && a.length == 4) {
            return new UUID((long) a[0] << 32 | (a[1] & 0xffffffffL), (long) a[2] << 32 | (a[3] & 0xffffffffL));
        }
        return null;
    }

    protected double prop(int prop, double fallback) {
        Native.scratch();
        int[] status = new int[1];
        double value = Api.prop(uuid, prop, status);
        Double own = keptValue(prop);
        if (own != null) {
            return own;
        }
        if (status[0] != SoulCore.status.OK && Ctx.asyncTask()) {
            // an async task of a plugin: Paper answers there, the server on the entity's world
            return onOwner(() -> prop(prop, fallback), fallback);
        }
        return status[0] == SoulCore.status.OK ? value : fallback;
    }

    /** The kept value of a property ({@link #keep}), null when none. */
    final Double keptValue(int prop) {
        java.util.Map<Integer, Double> k = kept;
        return k == null ? null : k.get(prop);
    }

    /** The server took a value of the property again: the kept one goes. */
    final void unkeep(int prop) {
        java.util.Map<Integer, Double> k = kept;
        if (k != null) {
            k.remove(prop);
        }
    }

    /**
     * Values of properties a plugin set that the server keeps no state for on this entity
     * (Paper keeps every Entity and LivingEntity field on every entity, a player's AI flag or
     * silence, an item's freeze ticks): read back instead of the server's, without effect, until
     * the server takes a value again. Null until one.
     */
    private volatile java.util.Map<Integer, Double> kept;

    /** A kept value that is no server property: the invulnerable ticks of an entity that is not living. */
    static final int KEPT_INVULNERABLE_TIME = -1;

    /** A kept value that is no server property: the default gravity of an entity that was removed. */
    static final int KEPT_DEFAULT_GRAVITY = -2;

    /** A kept value that is no server property: whether a living entity that is no mob picks up items (Paper's own field: players do, others not). */
    static final int KEPT_PICKUP = -3;

    /** A kept value that is no server property: Paper's persistent invisibility ({@code Entity.setInvisible}), which an armor stand's {@code setVisible(true)} does not lift. */
    static final int KEPT_PERSISTENT_INVISIBLE = -5;
    /** A kept mark of an entity a plugin converted (a villager it zombified): no snapshot is made of it any more. */
    static final int KEPT_CONVERTED = -6;

    public final void keep(int prop, double value) {
        java.util.Map<Integer, Double> k = kept;
        if (k == null) {
            synchronized (this) {
                k = kept;
                if (k == null) {
                    kept = k = new java.util.concurrent.ConcurrentHashMap<>();
                }
            }
        }
        k.put(prop, value);
    }

    /** The kept value of a property the server has none of here, else {@code fallback}. */
    public final double kept(int prop, double fallback) {
        java.util.Map<Integer, Double> k = kept;
        Double v = k == null ? null : k.get(prop);
        return v != null ? v : fallback;
    }

    @Override
    public boolean isInWater() {
        org.bukkit.block.Block b = getLocation().getBlock();
        org.bukkit.Material type = b.getType();
        return type == org.bukkit.Material.WATER
                || type == org.bukkit.Material.BUBBLE_COLUMN
                || b.getBlockData().getAsString().contains("waterlogged=true");
    }

    @Override
    public float getFallDistance() {
        return (float) prop(SoulEntities.prop.FALL_DISTANCE, 0);
    }

    @Override
    public void setFallDistance(float distance) {
        Native.scratch();
        int status = Api.setProp(uuid, SoulEntities.prop.FALL_DISTANCE, Math.max(0, distance));
        // A player answers INVALID_ARGUMENT only while the world has lent it out (the events of
        // its own packets, NoCheatPlus' teleport handler): its world takes the value, nothing is
        // kept that would hide the server's fall distance from then on.
        if (status == SoulCore.status.WRONG_OWNER
                || Ctx.current().address() == 0
                || status == SoulCore.status.INVALID_ARGUMENT && this instanceof VPlayer) {
            // Not on the entity's world (a plugin command, an async task, Essentials' /fly): the world takes it.
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                Native.scratch();
                Api.setProp(uuid, SoulEntities.prop.FALL_DISTANCE, Math.max(0, distance));
            });
            return;
        }
        if (status == SoulCore.status.INVALID_ARGUMENT) {
            keep(SoulEntities.prop.FALL_DISTANCE, Math.max(0, distance));
            return;
        }
        Ctx.check(status, "Entity.setFallDistance");
        unkeep(SoulEntities.prop.FALL_DISTANCE);
    }

    /** The server's tame flag; an owner where the server keeps none (layer-only entities). */
    public boolean isTamed() {
        int[] status = new int[1];
        Native.scratch();
        double tame = Api.prop(uuid, SoulEntities.prop.TAMED, status);
        return status[0] == SoulCore.status.OK ? tame != 0 : getOwnerUniqueId() != null;
    }

    public UUID getOwnerUniqueId() {
        return uuidOf(data().get("Owner"));
    }

    public org.bukkit.entity.AnimalTamer getOwner() {
        UUID owner = getOwnerUniqueId();
        if (owner == null) {
            return null;
        }
        VPlayer p = Layer.server.players.get(owner);
        return p != null ? p : org.bukkit.Bukkit.getOfflinePlayer(owner);
    }

    public org.bukkit.projectiles.ProjectileSource getShooter() {
        UUID owner = uuidOf(data().get("Owner"));
        if (owner == null || owner.getMostSignificantBits() == 0 && owner.getLeastSignificantBits() == 0) {
            return VBlockSources.shooter(getUniqueId());
        }
        Entity e = WorldEvents.entity(world, owner, null);
        return e instanceof org.bukkit.projectiles.ProjectileSource ps ? ps : null;
    }

    public double getHealth() {
        return prop(SoulEntities.prop.HEALTH, 0);
    }

    public double getWidth() {
        return prop(SoulEntities.prop.WIDTH, 0);
    }

    public double getHeight() {
        return prop(SoulEntities.prop.HEIGHT, 0);
    }

    public org.bukkit.util.BoundingBox getBoundingBox() {
        Location at = getLocation();
        double half = getWidth() / 2;
        return new org.bukkit.util.BoundingBox(
                at.getX() - half,
                at.getY(),
                at.getZ() - half,
                at.getX() + half,
                at.getY() + getHeight(),
                at.getZ() + half);
    }

    // ----- The last damage (entities here are views by UUID: kept per UUID, bounded)

    private static final java.util.Map<UUID, org.bukkit.event.entity.EntityDamageEvent> LAST_DAMAGE =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final int LAST_DAMAGE_LIMIT = 8192;

    public org.bukkit.event.entity.EntityDamageEvent getLastDamageCause() {
        return LAST_DAMAGE.get(uuid);
    }

    public void setLastDamageCause(org.bukkit.event.entity.EntityDamageEvent event) {
        rememberDamage(uuid, event);
    }

    /** Records an entity's last damage (null forgets it). */
    static void rememberDamage(UUID id, org.bukkit.event.entity.EntityDamageEvent event) {
        if (event == null) {
            LAST_DAMAGE.remove(id);
            return;
        }
        if (LAST_DAMAGE.size() >= LAST_DAMAGE_LIMIT && !LAST_DAMAGE.containsKey(id)) {
            LAST_DAMAGE.clear();
        }
        LAST_DAMAGE.put(id, event);
    }

    static boolean hasLastDamage(UUID id) {
        return LAST_DAMAGE.containsKey(id);
    }

    public int getAge() {
        return (int) prop(SoulEntities.prop.AGE, 0);
    }

    public boolean isAdult() {
        return !isBaby();
    }

    /** A baby: NBT IsBaby for zombies and piglins, a negative age for animals and villagers. */
    public boolean isBaby() {
        Object flag = nbt().get("IsBaby");
        if (flag != null) {
            return Boolean.TRUE.equals(flag) || number(flag) != 0;
        }
        return getAge() < 0;
    }

    public void setBaby(boolean baby) {
        if (nbt().containsKey("IsBaby")) {
            mergeNbt("{IsBaby:" + baby + "}");
        } else if (baby != (getAge() < 0)) {
            setAge(baby ? -24000 : 0);
        }
    }

    public void setBaby() {
        setBaby(true);
    }

    public void setAdult() {
        setBaby(false);
    }

    public void setAge(int age) {
        setProp(SoulEntities.prop.AGE, age, "Ageable.setAge");
    }

    public boolean isDead() {
        return !isValid();
    }

    /**
     * A call of an implemented API method failed with {@code e} (generated guard, {@link Impl}):
     * returns when the entity is gone, so the guard answers as Paper's detached entity does
     * ({@link #goneValue}), else throws {@code e} on.
     */
    public static void gone(Object self, IllegalStateException e) {
        if (!(self instanceof VEntity v)
                || e.getClass() == IllegalStateException.class && ANSWERS.contains(e.getMessage())
                || !v.goneNow()) {
            throw e;
        }
    }

    /** The messages of {@link IllegalStateException}s that are the API's answer itself, for a gone entity too (as Paper's). */
    private static final java.util.Set<String> ANSWERS = java.util.Set.of(
            "Entity not leashed",
            "Cannot wakeup if not sleeping",
            "Entity not converting",
            "The entity is not converting");

    /** An {@link IllegalStateException} the API answers ({@link #ANSWERS}): a gone entity's guard throws it on. */
    static IllegalStateException answer(String message) {
        assert ANSWERS.contains(message) : message;
        return new IllegalStateException(message);
    }

    /** What plugins set while the entity was gone (property -> value), as Paper's detached entity keeps it; null when nothing. */
    private volatile java.util.Map<String, Object> detached;

    /** A guarded setter ({@link Impl}) found the entity gone: keeps {@code value} for the getters of {@code key}. */
    public static void detach(Object self, String key, Object value) {
        if (self instanceof VEntity v && !derived(v, key)) {
            var map = v.detached;
            if (map == null) {
                synchronized (v) {
                    map = v.detached;
                    if (map == null) {
                        v.detached = map = java.util.Collections.synchronizedMap(new java.util.HashMap<>());
                    }
                }
            }
            map.put(key, value);
        }
    }

    /**
     * Properties Paper's detached entity does not keep as set: absorption is capped by the max
     * absorption attribute, the active item time and the saddle need an item, a zombie's age only
     * says whether it is a baby, an armor stand's body yaw is its yaw.
     */
    private static boolean derived(VEntity v, String key) {
        return switch (key) {
            case "AbsorptionAmount", "ActiveItemRemainingTime", "Saddle" -> true;
            case "Age" -> v instanceof org.bukkit.entity.Zombie;
            // an armor stand's body follows its yaw (setBodyYaw turns its head)
            case "BodyYaw" -> v instanceof org.bukkit.entity.ArmorStand;
            default -> false;
        };
    }

    /**
     * Whether a guarded getter of {@code key} answers what a plugin set while the entity was gone
     * ({@link #detached}); an entity that exists again forgets those values.
     */
    public static boolean detachedHas(Object self, String key, Class<?> type, boolean primitive) {
        if (!(self instanceof VEntity v) || v.detached == null) {
            return false;
        }
        var map = v.detached;
        if (!map.containsKey(key)) {
            return false;
        }
        if (!v.goneNow()) {
            v.detached = null;
            return false;
        }
        Object value = map.get(key);
        return value == null ? !primitive : type.isInstance(value);
    }

    public static Object detached(Object self, String key) {
        var map = ((VEntity) self).detached;
        return map == null ? null : map.get(key);
    }

    /** Whether the server has no such entity (any more); false where this thread cannot ask. */
    private boolean goneNow() {
        if (VWorldGaps.Unspawned.isUnspawned(this)) {
            return true;
        }
        var s = Native.scratch();
        return SoulEntities.location(Ctx.current(), s.uuid(uuid), s.alloc(SoulCore.Location.SIZE))
                == SoulCore.status.NOT_FOUND;
    }

    /** What a gone entity answers for a reference type: an empty collection, array or optional, else null. */
    public static Object goneValue(Class<?> type) {
        if (type == java.util.List.class || type == java.util.Collection.class || type == Iterable.class) {
            return java.util.List.of();
        }
        if (type == java.util.Set.class) {
            return java.util.Set.of();
        }
        if (type == java.util.Map.class) {
            return java.util.Map.of();
        }
        if (type == java.util.Optional.class) {
            return java.util.Optional.empty();
        }
        if (type == java.util.concurrent.CompletableFuture.class) {
            return java.util.concurrent.CompletableFuture.completedFuture(null);
        }
        if (type.isArray()) {
            return java.lang.reflect.Array.newInstance(type.getComponentType(), 0);
        }
        return null;
    }

    // ----- Properties the server reports per entity (SoulEntities.prop)

    /**
     * Runs an owner-bound call of a layer async task on the entity's world, waiting for it:
     * Paper allows such calls there ({@link Ctx#asyncTask}). An entity that is no longer in its
     * world (a mob that despawned before the task got to it) answers {@code gone}, as Paper's
     * removed entities answer instead of failing.
     */
    protected final <T> T onOwner(java.util.function.Supplier<T> body, T gone) {
        return Layer.server.scheduler.onWorldAndWait(worldId(), () -> {
            try {
                return body.get();
            } catch (IllegalStateException e) {
                if (inWorld()) {
                    throw e;
                }
                return gone;
            }
        });
    }

    /** Whether the entity is in its world; on the world's owner. */
    private boolean inWorld() {
        var s = Native.scratch();
        return SoulEntities.location(Ctx.current(), s.uuid(uuid), s.alloc(SoulCore.Location.SIZE))
                == SoulCore.status.OK;
    }

    /**
     * Makes a write now when the running callback owns the entity, else (an event fired while its
     * world ticks, which only reads it) in its world's next tick, as Paper allows it there. One
     * the server keeps no state for on this kind of entity (the custom name of a dropped item)
     * is left as it is instead of failing the plugin, as {@link #setProp} does.
     */
    // ReturnValueIgnored: the write is retried for its effect; a status after the event has no caller to go to.
    @SuppressWarnings("ReturnValueIgnored")
    protected final void write(java.util.function.IntSupplier call, String what) {
        if (Ctx.asyncTask()) {
            onOwner(
                    () -> {
                        Ctx.check(call.getAsInt(), what);
                        return null;
                    },
                    null);
            return;
        }
        int status = call.getAsInt();
        if (status == SoulCore.status.WRONG_OWNER && Ctx.current().address() != 0) {
            Layer.server.scheduler.onWorld(worldId(), call::getAsInt);
            return;
        }
        if (status != SoulCore.status.UNSUPPORTED) {
            Ctx.check(status, what);
        }
    }

    /**
     * Changes a property: now when the running callback owns the entity, else (an event fired
     * while its world ticks, which only reads it) in its world's next tick. One the server keeps
     * no state for on this kind of entity (e.g. the glowing tag of a mob) is left as it is
     * instead of failing the plugin.
     */
    protected void setProp(int prop, double value, String what) {
        if (Ctx.asyncTask()) {
            onOwner(
                    () -> {
                        setProp(prop, value, what);
                        return null;
                    },
                    null);
            return;
        }
        Native.scratch();
        int status = Api.setProp(uuid, prop, value);
        if (status == SoulCore.status.WRONG_OWNER && Ctx.current().address() != 0) {
            Layer.server.scheduler.onWorld(worldId(), () -> {
                Native.scratch();
                Api.setProp(uuid, prop, value);
            });
            return;
        }
        if (status == SoulCore.status.INVALID_ARGUMENT || status == SoulCore.status.UNSUPPORTED) {
            keep(prop, value);
        } else {
            Ctx.check(status, what);
            unkeep(prop);
        }
    }

    @Override
    public double getX() {
        return getLocation().getX();
    }

    @Override
    public double getY() {
        return getLocation().getY();
    }

    @Override
    public double getZ() {
        return getLocation().getZ();
    }

    @Override
    public float getYaw() {
        return getLocation().getYaw();
    }

    @Override
    public float getPitch() {
        return getLocation().getPitch();
    }

    @Override
    public org.bukkit.block.BlockFace getFacing() {
        // Vanilla's getMotionDirection: Direction.fromYRot, a minecart's turned clockwise (its opposite's when flipped)
        int turn =
                this instanceof org.bukkit.entity.Minecart ? (VEntityKinds.bool(this, "FlippedRotation") ? 3 : 1) : 0;
        return switch (Math.floorMod((int) Math.floor(getYaw() / 90.0 + 0.5) + turn, 4)) {
            case 0 -> org.bukkit.block.BlockFace.SOUTH;
            case 1 -> org.bukkit.block.BlockFace.WEST;
            case 2 -> org.bukkit.block.BlockFace.NORTH;
            default -> org.bukkit.block.BlockFace.EAST;
        };
    }

    @Override
    public org.bukkit.entity.Pose getPose() {
        int pose = (int) prop(SoulEntities.prop.POSE, -1);
        org.bukkit.entity.Pose[] poses = org.bukkit.entity.Pose.values();
        if (pose >= 0 && pose < poses.length) {
            return poses[pose];
        }
        return isSneaking() ? org.bukkit.entity.Pose.SNEAKING : org.bukkit.entity.Pose.STANDING;
    }

    /** Asleep in a bed: the entity's data has its {@code sleeping_pos} (living entities). */
    public boolean isSleeping() {
        return nbt().containsKey("sleeping_pos");
    }

    @Override
    public boolean isOnGround() {
        if (this instanceof VPlayer player && player.movedFrom != null && Ctx.mine()) {
            return player.movedOnGround;
        }
        return prop(SoulEntities.prop.ON_GROUND, 0) != 0;
    }

    @Override
    public boolean isSneaking() {
        return prop(SoulEntities.prop.SNEAKING, 0) != 0;
    }

    public boolean isSprinting() {
        return prop(SoulEntities.prop.SPRINTING, 0) != 0;
    }

    @Override
    public void setSneaking(boolean sneak) {
        setProp(SoulEntities.prop.SNEAKING, sneak ? 1 : 0, "Entity.setSneaking");
    }

    public void setSprinting(boolean sprinting) {
        setProp(SoulEntities.prop.SPRINTING, sprinting ? 1 : 0, "LivingEntity.setSprinting");
    }

    @Override
    public int getFireTicks() {
        return (int) prop(SoulEntities.prop.FIRE_TICKS, 0);
    }

    @Override
    public void setFireTicks(int ticks) {
        setProp(SoulEntities.prop.FIRE_TICKS, ticks, "Entity.setFireTicks");
    }

    @Override
    public int getMaxFireTicks() {
        // Vanilla's getFireImmuneTicks: 20 for players, 0 for every other entity.
        return this instanceof org.bukkit.entity.Player ? 20 : 0;
    }

    @Override
    public int getFreezeTicks() {
        return (int) prop(SoulEntities.prop.FREEZE_TICKS, 0);
    }

    @Override
    public void setFreezeTicks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("Freeze ticks cannot be less than 0");
        }
        setProp(SoulEntities.prop.FREEZE_TICKS, ticks, "Entity.setFreezeTicks");
    }

    @Override
    public int getMaxFreezeTicks() {
        return 140;
    }

    @Override
    public boolean isFrozen() {
        return getFreezeTicks() >= getMaxFreezeTicks();
    }

    @Override
    public boolean hasGravity() {
        return prop(SoulEntities.prop.NO_GRAVITY, 0) == 0;
    }

    @Override
    public void setGravity(boolean gravity) {
        setProp(SoulEntities.prop.NO_GRAVITY, gravity ? 0 : 1, "Entity.setGravity");
    }

    @Override
    public boolean isSilent() {
        return prop(SoulEntities.prop.SILENT, 0) != 0;
    }

    @Override
    public void setSilent(boolean silent) {
        setProp(SoulEntities.prop.SILENT, silent ? 1 : 0, "Entity.setSilent");
    }

    @Override
    public boolean isGlowing() {
        return prop(SoulEntities.prop.GLOWING, 0) != 0;
    }

    @Override
    public void setGlowing(boolean glowing) {
        setProp(SoulEntities.prop.GLOWING, glowing ? 1 : 0, "Entity.setGlowing");
    }

    @Override
    public void setInvulnerable(boolean invulnerable) {
        setProp(SoulEntities.prop.INVULNERABLE, invulnerable ? 1 : 0, "Entity.setInvulnerable");
    }

    @Override
    public boolean isInvulnerable() {
        return prop(SoulEntities.prop.INVULNERABLE, 0) != 0;
    }

    /**
     * Vanilla's base check ({@code Entity.isInvulnerableToBase}): a removed entity, the
     * invulnerable tag unless the source bypasses it or comes from a creative player, and fall
     * damage for the entity types immune to it. Fire immunity of entity types is not part of the
     * server's data for plugins and is left out.
     */
    @Override
    public boolean isInvulnerableTo(org.bukkit.damage.DamageSource source) {
        if (!isValid()) {
            return true;
        }
        org.bukkit.damage.DamageType type = source.getDamageType();
        if (isInvulnerable()
                && !org.bukkit.tag.DamageTypeTags.BYPASSES_INVULNERABILITY.isTagged(type)
                && !(source.getCausingEntity() instanceof org.bukkit.entity.HumanEntity h
                        && h.getGameMode() == org.bukkit.GameMode.CREATIVE)) {
            return true;
        }
        return org.bukkit.tag.DamageTypeTags.IS_FALL.isTagged(type)
                && org.bukkit.Tag.ENTITY_TYPES_FALL_DAMAGE_IMMUNE.isTagged(getType());
    }

    @Override
    public boolean isPersistent() {
        return prop(SoulEntities.prop.SAVED, 1) != 0;
    }

    /** Whether the entity is saved with its chunk (a mob's despawning is {@code setPersistenceRequired}). */
    @Override
    public void setPersistent(boolean persistent) {
        setProp(SoulEntities.prop.SAVED, persistent ? 1 : 0, "Entity.setPersistent");
    }

    @Override
    public boolean isCustomNameVisible() {
        return prop(SoulEntities.prop.CUSTOM_NAME_VISIBLE, 0) != 0;
    }

    @Override
    public void setCustomNameVisible(boolean flag) {
        setProp(SoulEntities.prop.CUSTOM_NAME_VISIBLE, flag ? 1 : 0, "Entity.setCustomNameVisible");
    }

    @Override
    public boolean isInvisible() {
        return prop(SoulEntities.prop.INVISIBLE, 0) != 0;
    }

    @Override
    public void setInvisible(boolean invisible) {
        // first: the setter of a removed entity fails, Paper's detached one keeps the flag
        keep(KEPT_PERSISTENT_INVISIBLE, invisible ? 1 : 0);
        setProp(SoulEntities.prop.INVISIBLE, invisible ? 1 : 0, "Entity.setInvisible");
    }

    @Override
    public int getTicksLived() {
        return (int) prop(SoulEntities.prop.TICKS_LIVED, 0);
    }

    @Override
    public void setTicksLived(int value) {
        if (value <= 0) {
            throw new IllegalArgumentException("Age value (" + value + ") must be positive");
        }
        setProp(SoulEntities.prop.TICKS_LIVED, value, "Entity.setTicksLived");
    }

    @Override
    public int getPortalCooldown() {
        return (int) prop(SoulEntities.prop.PORTAL_COOLDOWN, 0);
    }

    @Override
    public void setPortalCooldown(int cooldown) {
        // as Paper: any int (a negative cooldown counts as none)
        setProp(SoulEntities.prop.PORTAL_COOLDOWN, cooldown, "Entity.setPortalCooldown");
    }

    @Override
    public boolean isInLava() {
        return getLocation().getBlock().getType() == org.bukkit.Material.LAVA;
    }

    @Override
    public boolean isInWorld() {
        return !VWorldGaps.Unspawned.isUnspawned(this);
    }

    @Override
    public org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason getEntitySpawnReason() {
        return VWorldGaps.Unspawned.isUnspawned(this)
                ? org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.DEFAULT
                : VEntityTraits.spawnReason(this);
    }

    /** Paper's: spawned by a monster spawner (trial spawners are not). */
    @Override
    public boolean fromMobSpawner() {
        return getEntitySpawnReason() == org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.SPAWNER;
    }

    /** Where the entity entered the world first (Paper's origin, saved with it); null for one the server did not see spawn. */
    @Override
    public Location getOrigin() {
        return VWorldGaps.Unspawned.isUnspawned(this) ? null : VEntityTraits.origin(this);
    }

    @Override
    public double getDefaultGravity() {
        if (removedData != null) {
            return kept(KEPT_DEFAULT_GRAVITY, 0);
        }
        return VEntityTraits.number(this, VEntityTraits.DEFAULT_GRAVITY, "Entity.getDefaultGravity");
    }

    @Override
    public boolean hasNoPhysics() {
        return VEntityTraits.flag(this, VEntityTraits.NO_PHYSICS, "Entity.hasNoPhysics");
    }

    @Override
    public void setNoPhysics(boolean noPhysics) {
        VEntityTraits.set(this, VEntityTraits.NO_PHYSICS, noPhysics, "Entity.setNoPhysics");
    }

    /** Paper's: the pose; {@code fixed} keeps the entity's own tick from changing it until a pose is set without. */
    @Override
    public void setPose(org.bukkit.entity.Pose pose, boolean fixed) {
        VEntityKinds.notNull(pose, "Pose");
        ApiEvents.pose(this, getPose(), pose);
        if (removedData != null) {
            // as Paper's removed entity: the pose reads back what was set
            keep(SoulEntities.prop.POSE, pose.ordinal());
        }
        VEntityTraits.set(this, VEntityTraits.POSE_FIXED, true, "Entity.setPose");
        setProp(SoulEntities.prop.POSE, pose.ordinal(), "Entity.setPose");
        if (!fixed) {
            VEntityTraits.set(this, VEntityTraits.POSE_FIXED, false, "Entity.setPose");
        }
    }

    /** Adds an entity a plugin created ({@code createEntity}) to the location's world; false once it is in one. */
    @Override
    public boolean spawnAt(Location location, org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason reason) {
        // as Paper: a missing location, world or reason fails with a NullPointerException
        java.util.Objects.requireNonNull(location, "Location");
        java.util.Objects.requireNonNull(reason, "Spawn reason");
        java.util.Objects.requireNonNull(location.getWorld(), "Location has no world");
        return VWorldGaps.Unspawned.isUnspawned(this)
                && VWorldGaps.Unspawned.spawn(this, location, location.getWorld()) != null;
    }

    @Override
    public boolean isTicking() {
        return true;
    }

    // ----- Motion, teleports, removal

    /** The entity's data as NBT (also for players), empty when it cannot be read. */
    private java.util.Map<String, Object> nbt() {
        String snbt = NativeAccess.entityData(this);
        return snbt == null ? java.util.Map.of() : Snbt.compound(snbt);
    }

    private static double number(Object o) {
        return o instanceof Number n ? n.doubleValue() : 0;
    }

    @Override
    public org.bukkit.util.Vector getVelocity() {
        if (nbt().get("Motion") instanceof List<?> m && m.size() == 3) {
            return new org.bukkit.util.Vector(number(m.get(0)), number(m.get(1)), number(m.get(2)));
        }
        return new org.bukkit.util.Vector();
    }

    @Override
    public void setVelocity(org.bukkit.util.Vector velocity) {
        velocity.checkFinite();
        double x = velocity.getX();
        double y = velocity.getY();
        double z = velocity.getZ();
        write(
                () -> {
                    var s = Native.scratch();
                    return SoulEntities.set_velocity(Ctx.current(), s.uuid(uuid), s.vec3(x, y, z));
                },
                "Entity.setVelocity");
    }

    @Override
    public boolean teleport(Location location) {
        return teleport(location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    @Override
    public boolean teleport(Location location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        if (location == null) {
            throw new IllegalArgumentException("location cannot be null");
        }
        Location to = location.clone();
        if (to.getWorld() == null) {
            to.setWorld(getWorld());
        }
        // as Paper: a vehicle with passengers stays (before any event)
        if (!getPassengers().isEmpty()) {
            return false;
        }
        // Paper's EntityTeleportEvent of a plugin's teleport.
        to = ApiEvents.teleport(this, to);
        if (to == null) {
            return false;
        }
        if (to.getWorld() == null) {
            to.setWorld(getWorld());
        }
        var s = Native.scratch();
        MemorySegment loc = EntityApi.location(s, to, worldId());
        return SoulEntities.teleport(Ctx.current(), s.uuid(uuid), loc) == SoulCore.status.OK;
    }

    @Override
    public boolean teleport(Entity destination) {
        return teleport(destination.getLocation());
    }

    /**
     * Paper's asynchronous teleport: a player moves at once from any thread, another entity in
     * its world's next tick; the future completes in that tick (Paper's waits for the chunk), so
     * code after the call never sees it done.
     */
    @Override
    public java.util.concurrent.CompletableFuture<Boolean> teleportAsync(
            Location location,
            org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause,
            io.papermc.paper.entity.TeleportFlag... flags) {
        if (location == null || this instanceof VPlayer && location.getWorld() == null) {
            throw new IllegalArgumentException("location" + (location == null ? "" : ".world") + " cannot be null");
        }
        var future = new java.util.concurrent.CompletableFuture<Boolean>();
        if (this instanceof VPlayer player) {
            boolean moved = player.teleport(location, cause, false);
            Layer.server.scheduler.onWorld(worldId(), () -> future.complete(moved));
            return future;
        }
        Layer.server.scheduler.onWorld(worldId(), () -> {
            try {
                future.complete(teleport(location, cause));
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    @Override
    public boolean teleport(Entity destination, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        return teleport(destination.getLocation(), cause);
    }

    /** Turns the entity: a player with a teleport to where it is, other entities in place. */
    @Override
    public void setRotation(float yaw, float pitch) {
        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException(Float.isFinite(yaw) ? "pitch not finite" : "yaw not finite");
        }
        Location at = getLocation();
        at.setYaw(yaw);
        at.setPitch(pitch);
        if (this instanceof VPlayer player) {
            player.teleport(at, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN, false);
            return;
        }
        // Turned in place, also with passengers or in a vehicle; a living entity's head with it,
        // an armor stand's body too (Vanilla's armor stand keeps its body at its yaw).
        float y = Location.normalizeYaw(yaw);
        if (removedData != null) {
            // as Paper's removed entity: it turns, the location reads answer the new rotation
            lastYaw = y;
            lastPitch = Location.normalizePitch(pitch);
            return;
        }
        setProp(SoulEntities.prop.YAW, y, "Entity.setRotation");
        setProp(SoulEntities.prop.PITCH, Location.normalizePitch(pitch), "Entity.setRotation");
        if (this instanceof org.bukkit.entity.LivingEntity) {
            setProp(SoulEntities.prop.HEAD_YAW, y, "Entity.setRotation");
        }
        if (this instanceof org.bukkit.entity.ArmorStand) {
            setProp(SoulEntities.prop.BODY_YAW, y, "Entity.setRotation");
        }
    }

    @Override
    public void setRotation(io.papermc.paper.math.Angle yaw, io.papermc.paper.math.Angle pitch) {
        setRotation(yaw.degrees(), pitch.degrees());
    }

    @Override
    public void remove() {
        Object[] before = dataNow();
        if (before == null && removedData == null) {
            before = dyingData;
        }
        // Removing an entity that is already gone does nothing, as in Paper. As there, the
        // removal's events come in the call (the server's later ones are left out).
        if (before != null && !Ctx.asyncTask()) {
            ApiEvents.removed(this);
        } else if (!(this instanceof org.bukkit.entity.Player)
                && !Ctx.asyncTask()
                && Events.listens(org.bukkit.event.entity.EntityRemoveEvent.class)) {
            // Paper's setRemoved reports a plugin's removal of an entity that died before, too.
            ApiEvents.call(new org.bukkit.event.entity.EntityRemoveEvent(
                    this, org.bukkit.event.entity.EntityRemoveEvent.Cause.PLUGIN));
        }
        write(
                () -> {
                    int status =
                            SoulEntities.remove(Ctx.current(), Native.scratch().uuid(uuid));
                    return status == SoulCore.status.NOT_FOUND || status == SoulCore.status.NOT_LOADED
                            ? SoulCore.status.OK
                            : status;
                },
                "Entity.remove");
        NmsMode.removed(uuid);
        if (before != null) {
            keepData(before);
        }
    }

    /** The data, default gravity, no-damage ticks and size of the entity now, to keep with {@link #keepData} when a call may take it away; null for a player or a gone entity. */
    final Object[] dataNow() {
        String before = removedData == null && !(this instanceof org.bukkit.entity.Player)
                ? NativeAccess.entityData(this)
                : null;
        double gravity = 0;
        try {
            gravity = before == null ? 0 : getDefaultGravity();
        } catch (RuntimeException e) {
            // a server without the property: none kept
        }
        if (before == null) {
            return null;
        }
        return new Object[] {
            before,
            gravity,
            prop(SoulEntities.prop.NO_DAMAGE_TICKS, 0),
            prop(SoulEntities.prop.WIDTH, 0),
            prop(SoulEntities.prop.HEIGHT, 0),
            prop(SoulEntities.prop.POSE, -1)
        };
    }

    /** Keeps the data read before a call ({@link #dataNow}) when the entity is gone after it (an armor stand's kill), as Paper's detached entity keeps its fields. */
    final void keepIfGone(Object[] now) {
        if (now != null && removedData == null) {
            if (goneNow()) {
                keepData(now);
            } else {
                dyingData = now;
            }
        }
    }

    /** The data before a kill that left the entity dying: kept when it goes ({@link #remove}, {@link #detachData}). */
    private volatile Object[] dyingData;

    private void keepData(Object[] data) {
        String before = (String) data[0];
        keep(KEPT_DEFAULT_GRAVITY, (Double) data[1]);
        if (this instanceof org.bukkit.entity.LivingEntity) {
            // Paper's removed entity keeps its no-damage ticks
            keep(SoulEntities.prop.NO_DAMAGE_TICKS, (Double) data[2]);
        }
        // and its size (its eyes, its box)
        keep(SoulEntities.prop.WIDTH, (Double) data[3]);
        keep(SoulEntities.prop.HEIGHT, (Double) data[4]);
        if ((Double) data[5] >= 0) {
            // and its pose (a dead one's DYING)
            keep(SoulEntities.prop.POSE, (Double) data[5]);
        }
        removedRiders = new java.util.concurrent.CopyOnWriteArrayList<>();
        removedData = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(Snbt.compound(before)));
    }

    /**
     * The data of an entity this facade removed ({@link #remove}): Paper's removed entity keeps
     * its fields, so plugins read back what it had and what they set since. Null while the
     * entity is in its world.
     */
    volatile java.util.Map<String, Object> removedData;

    /** Starts {@link #removedData} empty for an entity that went without {@link #remove} (its data cannot be read any more). */
    final void detachData() {
        Object[] dying = dyingData;
        if (removedData == null && dying != null) {
            synchronized (this) {
                if (removedData == null) {
                    keepData(dying);
                }
            }
        }
        if (removedData == null) {
            synchronized (this) {
                if (removedData == null) {
                    removedRiders = new java.util.concurrent.CopyOnWriteArrayList<>();
                    removedData = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>());
                }
            }
        }
    }

    /** Paper's {@code valid} turned false: the entity left its world (removed, converted), its events are left out. */
    final boolean detached() {
        return removedData != null || kept(KEPT_CONVERTED, 0) != 0;
    }

    /** The passengers a plugin gave this entity after it removed it, as Paper's removed vehicle takes them. */
    private volatile List<Entity> removedRiders;

    /** Changes the kept data of an entity a plugin removed; false (nothing done) for an entity in its world. */
    static boolean editRemoved(Entity e, java.util.function.Consumer<java.util.Map<String, Object>> edit) {
        java.util.Map<String, Object> data = e instanceof VEntity v ? v.removedData : null;
        if (data == null) {
            return false;
        }
        synchronized (data) {
            edit.accept(data);
        }
        return true;
    }

    @Override
    public List<Entity> getNearbyEntities(double x, double y, double z) {
        List<Entity> result = new ArrayList<>(world.getNearbyEntities(getLocation(), x, y, z));
        result.remove(this);
        return result;
    }

    // ----- Vehicles

    @Override
    public Entity getVehicle() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulCore.Uuid.SIZE);
        int status = SoulEntities.vehicle(Ctx.current(), s.uuid(uuid), out);
        UUID vehicle;
        if (status == SoulCore.status.NOT_FOUND) {
            vehicle = null;
        } else if (status == SoulCore.status.WRONG_OWNER || status == SoulCore.status.WRONG_PHASE) {
            // From another thread (as getPassengers): the vehicle last read on the world's thread.
            vehicle = lastVehicle;
        } else {
            Ctx.check(status, "Entity.getVehicle");
            vehicle = Native.uuid(out);
        }
        if (status != SoulCore.status.WRONG_OWNER && status != SoulCore.status.WRONG_PHASE) {
            lastVehicle = vehicle;
        }
        return vehicle == null ? null : WorldEvents.entity(world, vehicle, null);
    }

    /** The vehicle last read on the world's owner, for reads from other threads. */
    private volatile UUID lastVehicle;

    @Override
    public boolean isInsideVehicle() {
        return getVehicle() != null;
    }

    @Override
    public boolean leaveVehicle() {
        if (!isInsideVehicle()) {
            return false;
        }
        var s = Native.scratch();
        return SoulEntities.dismount(Ctx.current(), s.uuid(uuid)) == SoulCore.status.OK;
    }

    @Override
    public boolean addPassenger(Entity passenger) {
        if (passenger == null) {
            return false;
        }
        if (passenger.equals(this)) {
            throw new IllegalArgumentException("Entity cannot ride itself.");
        }
        List<Entity> riders = removedRiders;
        if (riders == null && kept(KEPT_CONVERTED, 0) != 0) {
            // Paper's converted entity left its world at once: it takes passengers as a detached one
            synchronized (this) {
                if (removedRiders == null) {
                    removedRiders = new java.util.concurrent.CopyOnWriteArrayList<>();
                }
                riders = removedRiders;
            }
        }
        if (riders != null) {
            // Paper's detached vehicle: the mount events still fire (the server's do in the world)
            return riders.contains(passenger) || ApiEvents.mount(passenger, this) && riders.add(passenger);
        }
        var s = Native.scratch();
        MemorySegment rider = s.uuid(passenger.getUniqueId());
        int status = SoulEntities.mount(Ctx.current(), rider, s.uuid(uuid));
        if (status == SoulCore.status.NOT_FOUND && !(this instanceof org.bukkit.entity.Player) && goneNow()) {
            // a vehicle that went (killed, despawned) takes passengers as Paper's detached one does
            detachData();
            return ApiEvents.mount(passenger, this) && removedRiders.add(passenger);
        }
        return status == SoulCore.status.OK;
    }

    /** As Paper: the passenger stops riding whatever it rides, and the answer is true. */
    @Override
    public boolean removePassenger(Entity passenger) {
        if (passenger == null) {
            return false;
        }
        List<Entity> riders = removedRiders;
        if (riders != null) {
            riders.remove(passenger);
        } else {
            passenger.leaveVehicle();
        }
        return true;
    }

    @Override
    public boolean eject() {
        List<Entity> riders = removedRiders;
        if (riders != null) {
            boolean any = !riders.isEmpty();
            riders.clear();
            return any;
        }
        boolean any = false;
        for (Entity p : getPassengers()) {
            any |= p.leaveVehicle();
        }
        return any;
    }

    @Override
    @SuppressWarnings("deprecation")
    public Entity getPassenger() {
        List<Entity> passengers = getPassengers();
        return passengers.isEmpty() ? null : passengers.get(0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean setPassenger(Entity passenger) {
        if (this.equals(passenger)) {
            throw new IllegalArgumentException("Entity cannot ride itself.");
        }
        eject();
        // Vanilla's unforced mount: nothing rides a player (its type is not saved with the world)
        return passenger != null && !(this instanceof org.bukkit.entity.Player) && addPassenger(passenger);
    }

    // ----- Names and messages

    @Override
    public String getName() {
        String custom = getCustomName();
        if (custom != null) {
            return custom;
        }
        String name = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(typeName());
        if (!name.contains(".")) {
            return name;
        }
        StringBuilder b = new StringBuilder();
        for (String word : getType().name().toLowerCase(java.util.Locale.ROOT).split("_")) {
            if (!word.isEmpty()) {
                b.append(b.isEmpty() ? "" : " ")
                        .append(Character.toUpperCase(word.charAt(0)))
                        .append(word.substring(1));
            }
        }
        return b.toString();
    }

    /** Vanilla's name of an entity without a custom one: its type's, a dropped item's that of its stack. */
    private net.kyori.adventure.text.Component typeName() {
        if (this instanceof org.bukkit.entity.Item item) {
            return net.kyori.adventure.text.Component.translatable(
                    item.getItemStack().translationKey());
        }
        EntityType type = getType();
        return type == EntityType.UNKNOWN
                ? net.kyori.adventure.text.Component.text("unknown")
                : net.kyori.adventure.text.Component.translatable(type.translationKey());
    }

    @Override
    public net.kyori.adventure.text.Component name() {
        net.kyori.adventure.text.Component custom = customName();
        return custom != null ? custom : typeName();
    }

    @Override
    public net.kyori.adventure.text.Component customName() {
        if (Ctx.asyncTask()) {
            return onOwner(this::customName, null);
        }
        var s = Native.scratch();
        int[] status = new int[1];
        String json = Native.readString(buf -> status[0] = SoulEntities.name(Ctx.current(), s.uuid(uuid), buf));
        if (status[0] != SoulCore.status.OK && removedData == null && awaitsSpawn()) {
            // an entity of an event before it enters its world (a lightning strike, its world busy
            // with the strike): no name yet
            return null;
        }
        if (status[0] == SoulCore.status.NOT_FOUND) {
            if (removedData == null && awaitsSpawn()) {
                // an entity of an event before it enters its world (a lightning strike): no name yet
                return null;
            }
            // an entity out of its world (removed, a copy not spawned yet): the name in its kept data
            return VTileState.textOf(VEntityKinds.nbt(this).get("CustomName"));
        }
        Ctx.check(status[0], "Entity.customName");
        return net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson()
                .deserialize(json);
    }

    @Override
    public void customName(net.kyori.adventure.text.Component name) {
        String json = name == null ? "" : Texts.json(name);
        write(
                () -> {
                    var s = Native.scratch();
                    return SoulEntities.set_name(Ctx.current(), s.uuid(uuid), EntityApi.json(s, json));
                },
                "Entity.customName");
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getCustomName() {
        net.kyori.adventure.text.Component c = customName();
        return c == null
                ? null
                : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection()
                        .serialize(c);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setCustomName(String name) {
        customName(name == null || name.isEmpty() ? null : Texts.legacy(name));
    }

    /** Messages to entities that are not players go nowhere, as on Paper. */
    @Override
    public void sendMessage(String message) {}

    @Override
    public void sendMessage(String... messages) {}

    @Override
    public void sendMessage(UUID sender, String message) {}

    @Override
    public void sendMessage(UUID sender, String... messages) {}

    @Override
    public String getScoreboardEntryName() {
        return uuid.toString();
    }

    @Override
    public java.util.Set<String> getScoreboardTags() {
        java.util.Set<String> tags = new java.util.LinkedHashSet<>();
        if (nbt().get("Tags") instanceof List<?> l) {
            for (Object o : l) {
                tags.add(String.valueOf(o));
            }
        }
        return tags;
    }

    @Override
    public boolean addScoreboardTag(String tag) {
        java.util.Set<String> tags = getScoreboardTags();
        if (tags.size() >= 1024 || !tags.add(tag)) {
            return false;
        }
        return writeTags(tags);
    }

    @Override
    public boolean removeScoreboardTag(String tag) {
        java.util.Set<String> tags = getScoreboardTags();
        return tags.remove(tag) && writeTags(tags);
    }

    private boolean writeTags(java.util.Set<String> tags) {
        if (editRemoved(this, d -> d.put("Tags", new ArrayList<>(tags)))) {
            return true;
        }
        var s = Native.scratch();
        String snbt = "{Tags:" + Snbt.write(new ArrayList<>(tags)) + "}";
        return SoulEntities.merge_nbt(Ctx.current(), s.uuid(uuid), s.str(snbt)) == SoulCore.status.OK;
    }

    // ----- Permissions: entities that are not players share the defaults, as on Paper.

    private org.bukkit.permissions.PermissibleBase entityPerm() {
        return entityPermissible();
    }

    @Override
    public boolean isOp() {
        return false;
    }

    @Override
    public void setOp(boolean value) {
        // Entities are never operators: as on Paper, setting it changes nothing.
    }

    @Override
    public boolean isPermissionSet(String name) {
        return entityPerm().isPermissionSet(name);
    }

    @Override
    public boolean isPermissionSet(org.bukkit.permissions.Permission perm) {
        return entityPerm().isPermissionSet(perm);
    }

    @Override
    public boolean hasPermission(String name) {
        return entityPerm().hasPermission(name);
    }

    @Override
    public boolean hasPermission(org.bukkit.permissions.Permission perm) {
        return entityPerm().hasPermission(perm);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(
            org.bukkit.plugin.Plugin plugin, String name, boolean value) {
        return entityPerm().addAttachment(plugin, name, value);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin) {
        return entityPerm().addAttachment(plugin);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(
            org.bukkit.plugin.Plugin plugin, String name, boolean value, int ticks) {
        return entityPerm().addAttachment(plugin, name, value, ticks);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, int ticks) {
        return entityPerm().addAttachment(plugin, ticks);
    }

    @Override
    public void removeAttachment(org.bukkit.permissions.PermissionAttachment attachment) {
        entityPerm().removeAttachment(attachment);
    }

    @Override
    public void recalculatePermissions() {
        entityPerm().recalculatePermissions();
    }

    @Override
    public java.util.Set<org.bukkit.permissions.PermissionAttachmentInfo> getEffectivePermissions() {
        return entityPerm().getEffectivePermissions();
    }

    // ----- What LivingEntity asks often (plain public methods, see above)

    public double getMaxHealth() {
        return prop(SoulEntities.prop.MAX_HEALTH, 20);
    }

    /** As Paper: between 0 and the maximum health. */
    public void setHealth(double health) {
        if (health < 0 || health > getMaxHealth() || Double.isNaN(health)) {
            throw new IllegalArgumentException("Health value (" + health + ") must be between 0 and " + getMaxHealth());
        }
        setProp(SoulEntities.prop.HEALTH, health, "Damageable.setHealth");
    }

    /** The base of the {@code max_health} attribute; the health is capped to it. */
    @SuppressWarnings("removal")
    public void setMaxHealth(double health) {
        if (health <= 0) {
            throw new IllegalArgumentException("Max health amount (" + health + ") must be greater than 0");
        }
        setAttributeBase(org.bukkit.attribute.Attribute.MAX_HEALTH, health);
        if (getHealth() > health) {
            setProp(SoulEntities.prop.HEALTH, health, "Damageable.setMaxHealth");
        }
    }

    /** As Paper: the maximum health back to the {@code max_health} attribute's own default. */
    public void resetMaxHealth() {
        setMaxHealth(VEntityCore.attributeDefault(org.bukkit.attribute.Attribute.MAX_HEALTH));
    }

    public double getAbsorptionAmount() {
        return prop(SoulEntities.prop.ABSORPTION, 0);
    }

    public void setAbsorptionAmount(double amount) {
        if (amount < 0 || !Double.isFinite(amount)) {
            throw new IllegalArgumentException("amount < 0 or non-finite");
        }
        setProp(SoulEntities.prop.ABSORPTION, amount, "LivingEntity.setAbsorptionAmount");
    }

    public int getRemainingAir() {
        return (int) prop(SoulEntities.prop.AIR, 300);
    }

    public void setRemainingAir(int ticks) {
        setProp(SoulEntities.prop.AIR, ticks, "LivingEntity.setRemainingAir");
    }

    /** Only mobs have an AI (not players or armor stands), as on Paper. */
    public boolean hasAI() {
        return this instanceof org.bukkit.entity.Mob && prop(SoulEntities.prop.NO_AI, 0) == 0;
    }

    public void setAI(boolean ai) {
        if (!(this instanceof org.bukkit.entity.Mob)) {
            return;
        }
        setProp(SoulEntities.prop.NO_AI, ai ? 0 : 1, "LivingEntity.setAI");
    }

    /** Leashed: Vanilla saves the holder ({@code leash}: an UUID or a knot's position). */
    public boolean isLeashed() {
        return nbt().get("leash") != null;
    }

    /** As Paper: the old lead comes off without an item, then {@code setLeashedTo(holder, true)}; null only takes it off. */
    public boolean setLeashHolder(org.bukkit.entity.Entity holder) {
        return leash(this, holder);
    }

    /** {@code soulshale.entities} 1.6 {@code LEASH}: false for an entity that takes no lead or a dead holder. */
    static boolean leash(org.bukkit.entity.Entity e, org.bukkit.entity.Entity holder) {
        if (e instanceof VEntity v && v.removedData != null) {
            // Paper's removed mob takes a lead like a live one (no wither)
            if (!(e instanceof org.bukkit.entity.Mob) || e instanceof org.bukkit.entity.Wither) {
                return false;
            }
            return editRemoved(e, d -> {
                if (holder == null) {
                    d.remove("leash");
                } else {
                    d.put(
                            "leash",
                            new java.util.LinkedHashMap<>(
                                    java.util.Map.of("UUID", VEntityKinds.uuidNbt(holder.getUniqueId()))));
                }
            });
        }
        if (holder != null && (holder.isDead() || !holder.getWorld().equals(e.getWorld()))) {
            return false;
        }
        MemorySegment out = org.openbukkit.jvm.Native.scratch().alloc(SoulCore.Value.SIZE);
        int status = VEntityActions.act(
                e, SoulEntities.entity_action.LEASH, 0, holder == null ? null : holder.getUniqueId(), null, out);
        if (status == SoulCore.status.INVALID_ARGUMENT) {
            return false;
        }
        Ctx.check(status, "setLeashHolder");
        return out.get(java.lang.foreign.ValueLayout.JAVA_LONG, SoulCore.Value.i) != 0;
    }

    /** The holder of the leash: the entity of the saved UUID or the knot at the saved position (null until it is loaded). */
    public org.bukkit.entity.Entity getLeashHolder() {
        Object leash = nbt().get("leash");
        if (leash == null) {
            throw answer("Entity not leashed");
        }
        if (leash instanceof java.util.Map<?, ?> m) {
            UUID holder = uuidOf(m.get("UUID"));
            return holder == null ? null : org.bukkit.Bukkit.getEntity(holder);
        }
        if (leash instanceof int[] a && a.length == 3) {
            var box = new org.bukkit.util.BoundingBox(a[0], a[1], a[2], a[0] + 1, a[1] + 1, a[2] + 1);
            return world.getNearbyEntities(box, e -> e.getType() == org.bukkit.entity.EntityType.LEASH_KNOT).stream()
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    /** The {@code MobCategory} of the entity's type. */
    public org.bukkit.entity.SpawnCategory getSpawnCategory() {
        return VEntityCore.spawnCategory(getType());
    }

    public boolean addPotionEffect(org.bukkit.potion.PotionEffect effect) {
        int key = Api.key(effect.getType().getKey().toString());
        if (key == 0) {
            return false;
        }
        org.bukkit.potion.PotionEffect before = getPotionEffect(effect.getType());
        if (!ApiEvents.potionAdded(this, before, effect)) {
            return false;
        }
        var s = Native.scratch();
        int flags = (effect.isAmbient() ? SoulEntities.effect_flag.AMBIENT : 0)
                | (effect.hasParticles() ? 0 : SoulEntities.effect_flag.HIDE_PARTICLES)
                | (effect.hasIcon() ? 0 : SoulEntities.effect_flag.HIDE_ICON);
        MemorySegment spec = s.alloc(SoulEntities.EffectSpec.SIZE);
        spec.fill((byte) 0);
        spec.set(JAVA_INT, SoulEntities.EffectSpec.size, (int) SoulEntities.EffectSpec.SIZE);
        spec.set(JAVA_INT, SoulEntities.EffectSpec.effect, key);
        spec.set(JAVA_INT, SoulEntities.EffectSpec.duration_ticks, effect.isInfinite() ? -1 : effect.getDuration());
        spec.set(JAVA_INT, SoulEntities.EffectSpec.amplifier, effect.getAmplifier());
        spec.set(JAVA_INT, SoulEntities.EffectSpec.flags, flags);
        if (SoulEntities.add_effect(Ctx.current(), s.uuid(uuid), spec) != SoulCore.status.OK) {
            return false;
        }
        // Vanilla's addEffect: false when the effect it had stays as it was (a weaker or equal one, a
        // cancelled event of a player's)
        org.bukkit.potion.PotionEffect after = getPotionEffect(effect.getType());
        return after != null && !after.equals(before);
    }

    public boolean addPotionEffects(java.util.Collection<org.bukkit.potion.PotionEffect> effects) {
        boolean all = true;
        for (org.bukkit.potion.PotionEffect e : effects) {
            all &= addPotionEffect(e);
        }
        return all;
    }

    public void removePotionEffect(org.bukkit.potion.PotionEffectType type) {
        int key = Api.key(type.getKey().toString());
        if (key == 0 || !ApiEvents.potionRemoved(this, getPotionEffect(type))) {
            return;
        }
        var s = Native.scratch();
        SoulEntities.remove_effect(Ctx.current(), s.uuid(uuid), key);
    }

    public boolean clearActivePotionEffects() {
        java.util.Collection<org.bukkit.potion.PotionEffect> active = getActivePotionEffects();
        if (active.isEmpty()) {
            return false;
        }
        List<org.bukkit.potion.PotionEffect> cleared = ApiEvents.potionsCleared(this, active);
        var s = Native.scratch();
        if (cleared.size() == active.size()) {
            return SoulEntities.remove_effect(Ctx.current(), s.uuid(uuid), SoulCore.key.NONE) == SoulCore.status.OK;
        }
        boolean any = false;
        for (org.bukkit.potion.PotionEffect e : cleared) {
            int key = Api.key(e.getType().getKey().toString());
            any |= key != 0
                    && SoulEntities.remove_effect(
                                    Ctx.current(), Native.scratch().uuid(uuid), key)
                            == SoulCore.status.OK;
        }
        return any;
    }

    public java.util.Collection<org.bukkit.potion.PotionEffect> getActivePotionEffects() {
        return effects(nbt().get("active_effects"));
    }

    /** The {@code MobEffectInstance} list {@code effects} (NBT) as Bukkit effects. */
    private static List<org.bukkit.potion.PotionEffect> effects(Object effects) {
        List<org.bukkit.potion.PotionEffect> out = new ArrayList<>();
        if (effects instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof java.util.Map<?, ?> m) {
                    NamespacedKey key = NamespacedKey.fromString(String.valueOf(m.get("id")));
                    org.bukkit.potion.PotionEffectType type = key == null ? null : org.bukkit.Registry.EFFECT.get(key);
                    if (type == null) {
                        continue;
                    }
                    int duration = (int) number(m.get("duration"));
                    out.add(new org.bukkit.potion.PotionEffect(
                            type,
                            duration,
                            (int) number(m.get("amplifier")),
                            flag(m.get("ambient"), false),
                            flag(m.get("show_particles"), true),
                            flag(m.get("show_icon"), true)));
                }
            }
        }
        return out;
    }

    private static boolean flag(Object o, boolean fallback) {
        if (o instanceof Boolean b) {
            return b;
        }
        return o instanceof Number n ? n.intValue() != 0 : fallback;
    }

    public org.bukkit.potion.PotionEffect getPotionEffect(org.bukkit.potion.PotionEffectType type) {
        for (org.bukkit.potion.PotionEffect e : getActivePotionEffects()) {
            if (e.getType().equals(type)) {
                return e;
            }
        }
        return null;
    }

    public boolean hasPotionEffect(org.bukkit.potion.PotionEffectType type) {
        if (type == null) {
            throw new IllegalArgumentException("PotionEffectType cannot be null");
        }
        return getPotionEffect(type) != null;
    }

    // ----- Potion contents of tipped arrows (Arrow: those of the item it was shot as) and area
    // effect clouds (AreaEffectCloud)

    /** The entity's potion contents (a potion id or a compound), {@code null} when it has none. */
    private Object potionContents() {
        java.util.Map<String, Object> nbt = nbt();
        if (nbt.get("item") instanceof java.util.Map<?, ?> item
                && item.get("components") instanceof java.util.Map<?, ?> components) {
            return components.get("minecraft:potion_contents");
        }
        return nbt.get("potion_contents");
    }

    public org.bukkit.potion.PotionType getBasePotionType() {
        Object contents = potionContents();
        Object id = contents instanceof java.util.Map<?, ?> m ? m.get("potion") : contents;
        NamespacedKey key = id instanceof String text ? NamespacedKey.fromString(text) : null;
        if (key != null) {
            for (org.bukkit.potion.PotionType type : org.bukkit.potion.PotionType.values()) {
                if (key.equals(type.getKey())) {
                    return type;
                }
            }
        }
        return null;
    }

    public List<org.bukkit.potion.PotionEffect> getCustomEffects() {
        return potionContents() instanceof java.util.Map<?, ?> m ? effects(m.get("custom_effects")) : List.of();
    }

    public boolean hasCustomEffects() {
        return !getCustomEffects().isEmpty();
    }

    public boolean hasCustomEffect(org.bukkit.potion.PotionEffectType type) {
        for (org.bukkit.potion.PotionEffect e : getCustomEffects()) {
            if (e.getType().equals(type)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VEntity e && e.uuid.equals(uuid);
    }

    @Override
    public int hashCode() {
        return uuid.hashCode();
    }

    @Override
    public String toString() {
        return getClass().getSuperclass().getSimpleName() + "{uuid=" + uuid + "}";
    }

    // ----- Attributes of living entities (Attributable)

    /** An attribute of the entity, null when the entity has none. */
    public org.bukkit.attribute.AttributeInstance getAttribute(org.bukkit.attribute.Attribute attribute) {
        if (attribute == null) {
            throw new IllegalArgumentException("attribute cannot be null");
        }
        return attribute(attribute, true);
    }

    /** {@link #getAttribute} for the layer's own reads (Paper's {@code getAttributeValue}): no instance is made. */
    static org.bukkit.attribute.AttributeInstance attributeQuiet(
            org.bukkit.entity.Entity entity, org.bukkit.attribute.Attribute attribute) {
        return entity instanceof VEntity v
                ? v.attribute(attribute, false)
                : entity instanceof org.bukkit.attribute.Attributable a ? a.getAttribute(attribute) : null;
    }

    private org.bukkit.attribute.AttributeInstance attribute(org.bukkit.attribute.Attribute attribute, boolean touch) {
        if (attribute == null) {
            throw new IllegalArgumentException("attribute cannot be null");
        }
        if (Ctx.asyncTask()) {
            // asked from an async task (BetterHud's HUD updates): the entity's owner answers
            return onOwner(() -> attribute(attribute, touch), null);
        }
        int key = Api.key(attribute.getKey().toString());
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulEntities.AttributeValue.SIZE);
        if (key == 0 || SoulEntities.attribute(Ctx.current(), s.uuid(uuid), key, out) != SoulCore.status.OK) {
            return null;
        }
        if (touch) {
            touchAttribute(key);
        }
        return VAttribute.create(this, attribute);
    }

    /** The attributes whose instance {@link #touchAttribute} made, null before the first. */
    private java.util.Set<Integer> touchedAttributes;

    /**
     * Paper's {@code getAttribute} creates the entity's attribute instance ({@code AttributeMap.getInstance}), which
     * its save lists from then on: once per attribute, again later when the server cannot write now.
     */
    private void touchAttribute(int key) {
        java.util.Set<Integer> touched = touchedAttributes;
        if (touched != null && touched.contains(key)) {
            return;
        }
        int status;
        try {
            status =
                    SoulEntities.touch_attribute(Ctx.current(), Native.scratch().uuid(uuid), key);
        } catch (UnsupportedOperationException e) {
            status = SoulCore.status.OK; // an older server keeps no instances: nothing to make
        }
        if (status == SoulCore.status.WRONG_OWNER) {
            return;
        }
        if (touched == null) {
            touched = java.util.concurrent.ConcurrentHashMap.newKeySet();
            touchedAttributes = touched;
        }
        touched.add(key);
    }

    /** The base and value of an attribute ({@link VAttribute}). */
    double[] attribute(org.bukkit.attribute.Attribute attribute) {
        if (Ctx.asyncTask()) {
            return onOwner(() -> attribute(attribute), new double[] {0, 0});
        }
        int key = EntityApi.key(attribute.getKey().toString(), "AttributeInstance.getValue");
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulEntities.AttributeValue.SIZE);
        Ctx.check(SoulEntities.attribute(Ctx.current(), s.uuid(uuid), key, out), "AttributeInstance.getValue");
        return new double[] {
            out.get(JAVA_DOUBLE, SoulEntities.AttributeValue.base),
            out.get(JAVA_DOUBLE, SoulEntities.AttributeValue.value)
        };
    }

    void setAttributeBase(org.bukkit.attribute.Attribute attribute, double value) {
        int key = EntityApi.key(attribute.getKey().toString(), "AttributeInstance.setBaseValue");
        write(
                () -> SoulEntities.set_attribute_base(
                        Ctx.current(), Native.scratch().uuid(uuid), key, value),
                "AttributeInstance.setBaseValue");
    }

    /** An attribute modifier as the server reports it: id, amount and {@code attribute_op}. */
    record Modifier(String id, double amount, int operation) {}

    /** The modifiers of an attribute: its own, then for a player those of its equipment. */
    List<Modifier> attributeModifiers(org.bukkit.attribute.Attribute attribute) {
        if (Ctx.asyncTask()) {
            return onOwner(() -> attributeModifiers(attribute), List.of());
        }
        int key = EntityApi.key(attribute.getKey().toString(), "AttributeInstance.getModifiers");
        var s = Native.scratch();
        List<Modifier> out = new ArrayList<>();
        Ctx.check(
                Native.forEach(
                        sink -> SoulEntities.modifiers(Ctx.current(), s.uuid(uuid), key, sink),
                        m -> out.add(new Modifier(
                                Native.string(m.asSlice(SoulEntities.AttributeModifier.id, SoulCore.Str.SIZE)),
                                m.get(JAVA_DOUBLE, SoulEntities.AttributeModifier.amount),
                                m.get(JAVA_INT, SoulEntities.AttributeModifier.operation)))),
                "AttributeInstance.getModifiers");
        return out;
    }

    void attributeModifier(
            org.bukkit.attribute.Attribute attribute,
            org.bukkit.NamespacedKey id,
            double amount,
            int operation,
            boolean add) {
        if (Ctx.asyncTask()) {
            onOwner(
                    () -> {
                        attributeModifier(attribute, id, amount, operation, add);
                        return null;
                    },
                    null);
            return;
        }
        int key = EntityApi.key(
                attribute.getKey().toString(),
                add ? "AttributeInstance.addModifier" : "AttributeInstance.removeModifier");
        var s = Native.scratch();
        int status;
        if (add) {
            MemorySegment modifier = s.alloc(SoulEntities.AttributeModifier.SIZE);
            modifier.fill((byte) 0);
            modifier.asSlice(SoulEntities.AttributeModifier.id, SoulCore.Str.SIZE)
                    .copyFrom(s.str(id.toString()));
            modifier.set(JAVA_DOUBLE, SoulEntities.AttributeModifier.amount, amount);
            modifier.set(JAVA_INT, SoulEntities.AttributeModifier.operation, operation);
            status = SoulEntities.add_modifier(Ctx.current(), s.uuid(uuid), key, modifier);
        } else {
            status = SoulEntities.remove_modifier(Ctx.current(), s.uuid(uuid), key, s.str(id.toString()));
        }
        if (add || status != SoulCore.status.NOT_FOUND) {
            Ctx.check(status, add ? "AttributeInstance.addModifier" : "AttributeInstance.removeModifier");
        }
    }

    // ----- Target of mobs (Mob.getTarget/setTarget: ai.target/ai.set_target)

    public org.bukkit.entity.LivingEntity getTarget() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SoulCore.Uuid.SIZE);
        int status = SoulAi.target(Ctx.current(), s.uuid(uuid), out);
        if (status != SoulCore.status.OK) {
            // None, not a mob, or read off the mob's world (an async task): no target.
            if (status != SoulCore.status.NOT_FOUND
                    && status != SoulCore.status.INVALID_ARGUMENT
                    && status != SoulCore.status.WRONG_OWNER
                    && Ctx.current().address() != 0) {
                Ctx.check(status, "Mob.getTarget");
            }
            return null;
        }
        return WorldEvents.entity(world, Native.uuid(out), null) instanceof org.bukkit.entity.LivingEntity l ? l : null;
    }

    public void setTarget(org.bukkit.entity.LivingEntity target) {
        UUID to = target == null ? new UUID(0, 0) : target.getUniqueId();
        var s = Native.scratch();
        int status = SoulAi.set_target(Ctx.current(), s.uuid(uuid), s.uuid(to));
        if (status == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the mob's world (an async task, an event handler): the world takes it.
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                var t = Native.scratch();
                SoulAi.set_target(Ctx.current(), t.uuid(uuid), t.uuid(to));
            });
            return;
        }
        // ERROR: a plugin cancelled the target event; INVALID_ARGUMENT: a target it cannot attack.
        if (status != SoulCore.status.ERROR
                && status != SoulCore.status.INVALID_ARGUMENT
                && status != SoulCore.status.NOT_FOUND) {
            Ctx.check(status, "Mob.setTarget");
        }
    }

    // ----- Size of slimes and magma cubes (AbstractCubeMob: NBT Size is the size minus one) and
    // phantoms (NBT size)

    public int getSize() {
        java.util.Map<String, Object> nbt = nbt();
        if (nbt.get("Size") instanceof Number n) {
            return n.intValue() + 1;
        }
        return nbt.get("size") instanceof Number n ? n.intValue() : 1;
    }

    public void setSize(int size) {
        var s = Native.scratch();
        String snbt = nbt().containsKey("size")
                ? "{size:" + Math.max(0, Math.min(64, size)) + "}"
                : "{Size:" + Math.max(0, Math.min(126, size - 1)) + "}";
        SoulEntities.merge_nbt(Ctx.current(), s.uuid(uuid), s.str(snbt));
    }

    // ----- Options of living entities

    /** The equipment of a living entity (players override it with their inventory). */
    public org.bukkit.inventory.EntityEquipment getEquipment() {
        return VEquipment.of(this);
    }

    // ----- The item use of living entities (startUsingItem, stopUsingItem, completeUsingItem)

    /** The hand ({@code SoulCore.hand}) whose item this entity uses, -1 while it uses none. */
    private int itemUseHand() {
        return (int) prop(SoulEntities.prop.ITEM_USE_HAND, -1);
    }

    /**
     * Sets a property on the entity's world: now when the running callback owns it, else in the
     * world's next tick (Grim ends item use from the network threads).
     */
    private void setPropOnWorld(int prop, double value, String what) {
        Native.scratch();
        int status = Api.setProp(uuid, prop, value);
        if (status == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                Native.scratch();
                Api.setProp(uuid, prop, value);
            });
            return;
        }
        if (status != SoulCore.status.UNSUPPORTED) {
            Ctx.check(status, what);
        }
    }

    public boolean hasActiveItem() {
        return itemUseHand() >= 0;
    }

    public boolean isHandRaised() {
        return hasActiveItem();
    }

    public org.bukkit.inventory.EquipmentSlot getActiveItemHand() {
        // Vanilla's getUsedItemHand: the main hand unless the off hand is in use.
        return itemUseHand() == SoulCore.hand.OFF
                ? org.bukkit.inventory.EquipmentSlot.OFF_HAND
                : org.bukkit.inventory.EquipmentSlot.HAND;
    }

    public org.bukkit.inventory.EquipmentSlot getHandRaised() {
        return getActiveItemHand();
    }

    public org.bukkit.inventory.ItemStack getActiveItem() {
        int hand = itemUseHand();
        if (hand < 0) {
            return org.bukkit.inventory.ItemStack.empty();
        }
        var equipment = getEquipment();
        return hand == SoulCore.hand.OFF ? equipment.getItemInOffHand() : equipment.getItemInMainHand();
    }

    public org.bukkit.inventory.ItemStack getItemInUse() {
        var item = getActiveItem();
        return item.isEmpty() ? null : item;
    }

    public int getActiveItemRemainingTime() {
        if (!hasActiveItem()) {
            // Paper's field keeps what a plugin set while nothing is in use
            return (int) kept(KEPT_ITEM_USE_TICKS, 0);
        }
        return (int) prop(SoulEntities.prop.ITEM_USE_REMAINING, 0);
    }

    /** A kept value that is no server property: the item use ticks a plugin set while nothing was in use. */
    static final int KEPT_ITEM_USE_TICKS = -4;

    public void setActiveItemRemainingTime(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        if (ticks > 0 && !hasActiveItem()) {
            // as Paper: no more ticks than the active item's use duration, which is 0 without one
            throw new IllegalArgumentException("ticks must be <= the use duration of the active item");
        }
        setItemInUseTicks(ticks);
    }

    public int getItemInUseTicks() {
        return getActiveItemRemainingTime();
    }

    public void setItemInUseTicks(int ticks) {
        if (!hasActiveItem()) {
            keep(KEPT_ITEM_USE_TICKS, ticks);
            return;
        }
        setPropOnWorld(SoulEntities.prop.ITEM_USE_REMAINING, ticks, "LivingEntity.setActiveItemRemainingTime");
    }

    public void startUsingItem(org.bukkit.inventory.EquipmentSlot hand) {
        int code = switch (hand) {
            case HAND -> SoulCore.hand.MAIN;
            case OFF_HAND -> SoulCore.hand.OFF;
            default -> throw new IllegalArgumentException(hand + " is not a hand");
        };
        // Vanilla sets the remaining ticks anew (and stopUsingItem to 0): a kept value is gone
        keep(KEPT_ITEM_USE_TICKS, 0);
        setPropOnWorld(SoulEntities.prop.ITEM_USE_START, code, "LivingEntity.startUsingItem");
    }

    /** Vanilla's {@code stopUsingItem}: the use stops without the item's effect. */
    public void clearActiveItem() {
        keep(KEPT_ITEM_USE_TICKS, 0);
        setPropOnWorld(SoulEntities.prop.ITEM_USE_END, SoulEntities.item_use_end.STOP, "LivingEntity.clearActiveItem");
    }

    /** Vanilla's {@code completeUsingItem}: the use finishes now (food is eaten). */
    public void completeUsingActiveItem() {
        setPropOnWorld(
                SoulEntities.prop.ITEM_USE_END,
                SoulEntities.item_use_end.COMPLETE,
                "LivingEntity.completeUsingActiveItem");
    }

    /** Vanilla's {@code persistenceRequired}: the mob never despawns. */
    public boolean isPersistenceRequired() {
        return prop(SoulEntities.prop.PERSISTENT, 0) != 0;
    }

    public void setPersistenceRequired(boolean required) {
        setProp(SoulEntities.prop.PERSISTENT, required ? 1 : 0, "Mob.setPersistenceRequired");
    }

    /** A mob picks up items (NBT CanPickUpLoot). */
    public boolean getCanPickupItems() {
        if (!(this instanceof org.bukkit.entity.Mob)) {
            return kept(KEPT_PICKUP, this instanceof org.bukkit.entity.HumanEntity ? 1 : 0) != 0;
        }
        Object v = nbt().get("CanPickUpLoot");
        return Boolean.TRUE.equals(v) || number(v) != 0;
    }

    public void setCanPickupItems(boolean pickup) {
        if (!(this instanceof org.bukkit.entity.Mob)) {
            keep(KEPT_PICKUP, pickup ? 1 : 0);
            return;
        }
        mergeNbt("{CanPickUpLoot:" + pickup + "}");
    }

    /** The ticks of invulnerability a full hit gives (Vanilla's 20, ABI 1.1). */
    public int getMaximumNoDamageTicks() {
        return (int) prop(SoulEntities.prop.MAX_NO_DAMAGE_TICKS, 20);
    }

    public void setMaximumNoDamageTicks(int ticks) {
        setProp(SoulEntities.prop.MAX_NO_DAMAGE_TICKS, ticks, "LivingEntity.setMaximumNoDamageTicks");
    }

    /** Whether players see the entity unless a plugin shows or hides it for one (ABI 1.1). */
    @Override
    public boolean isVisibleByDefault() {
        return prop(SoulEntities.prop.VISIBLE_BY_DEFAULT, 1) != 0;
    }

    @Override
    public void setVisibleByDefault(boolean visible) {
        if (!visible && isVisibleByDefault()) {
            ApiEvents.hiddenByDefault(this);
        }
        setProp(SoulEntities.prop.VISIBLE_BY_DEFAULT, visible ? 1 : 0, "Entity.setVisibleByDefault");
    }

    // ----- Creepers (NBT powered, Fuse, ExplosionRadius, ignited)

    public boolean isPowered() {
        return Boolean.TRUE.equals(nbt().get("powered")) || number(nbt().get("powered")) != 0;
    }

    public void setPowered(boolean powered) {
        mergeNbt("{powered:" + powered + "}");
    }

    public int getMaxFuseTicks() {
        return (int) number(nbt().get("Fuse"));
    }

    public void setMaxFuseTicks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks < 0");
        }
        mergeNbt("{Fuse:" + ticks + "s}");
    }

    public int getExplosionRadius() {
        return (int) number(nbt().get("ExplosionRadius"));
    }

    public void setExplosionRadius(int radius) {
        if (radius < 0) {
            throw new IllegalArgumentException("radius < 0");
        }
        mergeNbt("{ExplosionRadius:" + radius + "b}");
    }

    public boolean isIgnited() {
        return Boolean.TRUE.equals(nbt().get("ignited")) || number(nbt().get("ignited")) != 0;
    }

    public void setIgnited(boolean ignited) {
        mergeNbt("{ignited:" + ignited + "}");
    }

    public void ignite() {
        setIgnited(true);
    }

    public void ignite(org.bukkit.entity.Entity igniter) {
        setIgnited(true);
    }

    /** Who lit the creeper: the server does not record it (as Vanilla), so none. */
    public org.bukkit.entity.Entity getIgniter() {
        return null;
    }

    // ----- Firework rockets (NBT Life, LifeTime, FireworksItem, ShotAtAngle)

    /** Merges into the entity's data; a removed or dead entity keeps it as Paper's detached entity keeps its fields. */
    private void mergeNbt(String snbt) {
        if (editRemoved(this, d -> VEntityKinds.mergeInto(d, Snbt.compound(snbt)))) {
            return;
        }
        var s = Native.scratch();
        int status = SoulEntities.merge_nbt(Ctx.current(), s.uuid(uuid), s.str(snbt));
        if (status == SoulCore.status.NOT_FOUND && !(this instanceof org.bukkit.entity.Player) && goneNow()) {
            detachData();
            editRemoved(this, d -> VEntityKinds.mergeInto(d, Snbt.compound(snbt)));
        }
    }

    @SuppressWarnings("unchecked")
    public org.bukkit.inventory.meta.FireworkMeta getFireworkMeta() {
        Object item = nbt().get("FireworksItem");
        VItemStack stack =
                item instanceof java.util.Map<?, ?> m ? VItemStack.fromSnbt(Snbt.write(m)) : VItemStack.empty();
        if (stack.getType() != org.bukkit.Material.FIREWORK_ROCKET) {
            stack = VItemStack.of(org.bukkit.Material.FIREWORK_ROCKET, 1);
        }
        return (org.bukkit.inventory.meta.FireworkMeta) stack.getItemMeta();
    }

    /** As Paper: the rocket's item, and its flight time from the meta's power (Vanilla's formula). */
    public void setFireworkMeta(org.bukkit.inventory.meta.FireworkMeta meta) {
        VItemStack stack = VItemStack.of(org.bukkit.Material.FIREWORK_ROCKET, 1);
        stack.setItemMeta(meta);
        java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current();
        int lifetime = 10 * (1 + (meta == null ? 0 : meta.getPower())) + r.nextInt(6) + r.nextInt(7);
        mergeNbt("{FireworksItem:" + stack.toSnbt() + ",LifeTime:" + lifetime + "}");
    }

    public void detonate() {
        mergeNbt("{Life:" + (int) number(nbt().get("LifeTime")) + "}");
    }

    public boolean isDetonated() {
        java.util.Map<String, Object> nbt = nbt();
        return number(nbt.get("Life")) > number(nbt.get("LifeTime"));
    }

    public int getTicksFlown() {
        return (int) number(nbt().get("Life"));
    }

    public void setTicksFlown(int ticks) {
        mergeNbt("{Life:" + ticks + "}");
    }

    public int getTicksToDetonate() {
        return (int) number(nbt().get("LifeTime"));
    }

    public void setTicksToDetonate(int ticks) {
        mergeNbt("{LifeTime:" + ticks + "}");
    }

    public boolean setLife(int ticks) {
        setTicksFlown(ticks);
        return true;
    }

    public boolean setMaxLife(int ticks) {
        setTicksToDetonate(ticks);
        return true;
    }

    public boolean isShotAtAngle() {
        return Boolean.TRUE.equals(nbt().get("ShotAtAngle")) || number(nbt().get("ShotAtAngle")) != 0;
    }

    public void setShotAtAngle(boolean angle) {
        mergeNbt("{ShotAtAngle:" + angle + "}");
    }

    private io.papermc.paper.threadedregions.scheduler.EntityScheduler scheduler;

    @Override
    public io.papermc.paper.threadedregions.scheduler.EntityScheduler getScheduler() {
        if (scheduler == null) {
            scheduler = VFolia.entity(this);
        }
        return scheduler;
    }

    private static final Entity.Spigot SPIGOT = new Entity.Spigot();

    @Override
    public Entity.Spigot spigot() {
        return SPIGOT;
    }
}
