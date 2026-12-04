// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.Abi;
import dev.soulshale.jvm.abi.Host;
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

import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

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
        if (type == null || type == EntityType.UNKNOWN || type == EntityType.PLAYER || type.getEntityClass() == null
                || !type.getEntityClass().isInterface()) {
            return create(world, uuid);
        }
        MethodHandle h = TYPED.computeIfAbsent(type, t -> {
            try {
                // NMS mode: living entities are CraftLivingEntity too (plugins cast to it).
                Class<? extends VEntity> base = NmsMode.running() && org.bukkit.entity.LivingEntity.class.isAssignableFrom(
                        t.getEntityClass()) ? org.bukkit.craftbukkit.entity.CraftLivingEntity.class : VEntity.class;
                Class<? extends VEntity> c = Impl.of(base, VEntityKinds.interfaces(t));
                return java.lang.invoke.MethodHandles.privateLookupIn(c, java.lang.invoke.MethodHandles.lookup())
                        .findConstructor(c, java.lang.invoke.MethodType.methodType(void.class, VWorld.class, UUID.class))
                        .asType(java.lang.invoke.MethodType.methodType(VEntity.class, VWorld.class, UUID.class));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        try {
            VEntity e = (VEntity) h.invokeExact(world, uuid);
            e.knownType = type;
            return e;
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** An entity about to be added at a place: reads before it exists answer from here. */
    static Entity pending(VWorld world, UUID uuid, EntityType type, Location at) {
        VEntity e = (VEntity) create(world, uuid, type);
        e.knownType = type;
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
            // Abi.entity_prop.NETWORK_ID (ABI 1.12); the id stays the entity's for its life.
            double id = prop(22, 0);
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
        var values = map == null ? null : map.get(key);
        return values == null ? List.of() : List.copyOf(values);
    }

    @Override
    public boolean hasMetadata(String key) {
        var map = METADATA.get(uuid);
        var values = map == null ? null : map.get(key);
        return values != null && !values.isEmpty();
    }

    @Override
    public void removeMetadata(String key, org.bukkit.plugin.Plugin owner) {
        var map = METADATA.get(uuid);
        var values = map == null ? null : map.get(key);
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
        boolean mine = Ctx.mine();
        if (mine && lastEpoch == Native.epoch && lastWorld != null) {
            // Nothing could have moved it since the last read (same read epoch).
            into.setWorld(lastWorld);
            into.set(lastX, lastY, lastZ);
            into.setYaw(lastYaw);
            into.setPitch(lastPitch);
            return into;
        }
        int w0 = worldId();
        var s = Native.scratch();
        MemorySegment out = s.alloc(Abi.Location.SIZE);
        int status = Host.entity_location(Ctx.current(), w0, s.uuid(uuid), out);
        if (status != Abi.status.OK) {
            // Outside its world's tick (e.g. PlayerQuitEvent, which the server fires after the
            // player left its world): the last position read.
            if (lastWorld == null) {
                Ctx.check(status, "Entity.getLocation");
            }
            into.setWorld(lastWorld);
            into.set(lastX, lastY, lastZ);
            into.setYaw(lastYaw);
            into.setPitch(lastPitch);
            return into;
        }
        VWorld w = Layer.server.world(out.get(JAVA_INT, Abi.Location.world));
        into.setWorld(w != null ? w : world);
        into.set(out.get(JAVA_DOUBLE, Abi.Location.pos + Abi.Vec3.x), out.get(JAVA_DOUBLE, Abi.Location.pos + Abi.Vec3.y),
                out.get(JAVA_DOUBLE, Abi.Location.pos + Abi.Vec3.z));
        into.setYaw(out.get(JAVA_FLOAT, Abi.Location.yaw));
        into.setPitch(out.get(JAVA_FLOAT, Abi.Location.pitch));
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
        }
        return into;
    }

    @Override
    public EntityType getType() {
        if (knownType != null) {
            return knownType;
        }
        int w0 = worldId();
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(128);
        Ctx.check(Host.entity_type(Ctx.current(), w0, s.uuid(uuid), buf), "Entity.getType");
        NamespacedKey key = NamespacedKey.fromString(Native.string(buf, true));
        for (EntityType t : EntityType.values()) {
            if (t != EntityType.UNKNOWN && key != null && key.getKey().equals(t.name().toLowerCase(java.util.Locale.ROOT))) {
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
        var s = Native.scratch();
        int cap = 16;
        MemorySegment out = s.alloc(Abi.Uuid.SIZE * cap);
        MemorySegment count = s.alloc(8);
        int status = Host.entity_passengers(Ctx.current(), worldId(), s.uuid(uuid), out, cap, count);
        List<UUID> ids;
        if (status == Abi.status.WRONG_OWNER) {
            ids = lastPassengers;
        } else {
            Ctx.check(status, "Entity.getPassengers");
            long n = Math.min(count.get(JAVA_LONG, 0), cap);
            ids = new ArrayList<>((int) n);
            for (long i = 0; i < n; i++) {
                ids.add(Native.uuid(out.asSlice(i * Abi.Uuid.SIZE, Abi.Uuid.SIZE)));
            }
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
        int cap = 64;
        while (true) {
            var s = Native.scratch();
            MemorySegment out = s.alloc(Abi.Uuid.SIZE * cap);
            MemorySegment count = s.alloc(8);
            if (Host.entity_viewers(Ctx.current(), worldId(), s.uuid(uuid), out, cap, count) != Abi.status.OK) {
                return java.util.Set.of();
            }
            long n = count.get(JAVA_LONG, 0);
            if (n <= cap) {
                java.util.Set<org.bukkit.entity.Player> result = new java.util.HashSet<>();
                for (long i = 0; i < n; i++) {
                    VPlayer player = Layer.server.players.get(Native.uuid(out.asSlice(i * Abi.Uuid.SIZE, Abi.Uuid.SIZE)));
                    if (player != null && player != this) {
                        result.add(player);
                    }
                }
                return result;
            }
            cap = (int) Math.min(n, 1 << 16);
        }
    }

    @Override
    public boolean isEmpty() {
        return getPassengers().isEmpty();
    }

    @Override
    public boolean isValid() {
        return true;
    }

    // ----- What the API interfaces of entity kinds ask often (Tameable, Projectile, Ageable,
    // Damageable). Plain public methods: a generated entity class whose interface declares them
    // uses these instead of throwing.

    private java.util.Map<String, Object> data() {
        if (Layer.server.players.containsKey(uuid)) {
            return java.util.Map.of();
        }
        String snbt = NativeAccess.entityData(this);
        return Snbt.compound(snbt);
    }

    private static UUID uuidOf(Object o) {
        if (o instanceof int[] a && a.length == 4) {
            return new UUID((long) a[0] << 32 | (a[1] & 0xffffffffL), (long) a[2] << 32 | (a[3] & 0xffffffffL));
        }
        return null;
    }

    protected double prop(int prop, double fallback) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(8);
        if (Host.entity_get(Ctx.current(), worldId(), s.uuid(uuid), prop, out) != Abi.status.OK) {
            return fallback;
        }
        return out.get(JAVA_DOUBLE, 0);
    }

    @Override
    public boolean isInWater() {
        org.bukkit.block.Block b = getLocation().getBlock();
        org.bukkit.Material type = b.getType();
        return type == org.bukkit.Material.WATER || type == org.bukkit.Material.BUBBLE_COLUMN
                || b.getBlockData().getAsString().contains("waterlogged=true");
    }

    @Override
    public float getFallDistance() {
        return (float) prop(Abi.entity_prop.FALL_DISTANCE, 0);
    }

    @Override
    public void setFallDistance(float distance) {
        var s = Native.scratch();
        int status = Host.entity_set(Ctx.current(), worldId(), s.uuid(uuid), Abi.entity_prop.FALL_DISTANCE, Math.max(0, distance));
        if (status == Abi.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the entity's world (a plugin command, an async task, Essentials' /fly): the world takes it.
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                var t = Native.scratch();
                Host.entity_set(Ctx.current(), world, t.uuid(uuid), Abi.entity_prop.FALL_DISTANCE, Math.max(0, distance));
            });
            return;
        }
        Ctx.check(status, "Entity.setFallDistance");
    }

    public boolean isTamed() {
        return getOwnerUniqueId() != null;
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
        if (owner == null) {
            return null;
        }
        Entity e = WorldEvents.entity(world, owner, null);
        return e instanceof org.bukkit.projectiles.ProjectileSource ps ? ps : null;
    }

    public double getHealth() {
        return prop(Abi.entity_prop.HEALTH, 0);
    }

    public double getWidth() {
        return prop(Abi.entity_prop.WIDTH, 0);
    }

    public double getHeight() {
        return prop(Abi.entity_prop.HEIGHT, 0);
    }

    public org.bukkit.util.BoundingBox getBoundingBox() {
        Location at = getLocation();
        double half = getWidth() / 2;
        return new org.bukkit.util.BoundingBox(at.getX() - half, at.getY(), at.getZ() - half, at.getX() + half,
                at.getY() + getHeight(), at.getZ() + half);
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
        return (int) prop(Abi.entity_prop.AGE, 0);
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
        setProp(Abi.entity_prop.AGE, age, "Ageable.setAge");
    }

    public boolean isDead() {
        return !isValid();
    }

    // ----- Properties the server reports per entity (entity_prop)

    /**
     * Changes a property. One the server keeps no state for on this kind of entity (e.g. the
     * glowing tag of a mob) is left as it is instead of failing the plugin.
     */
    protected void setProp(int prop, double value, String what) {
        var s = Native.scratch();
        int status = Host.entity_set(Ctx.current(), worldId(), s.uuid(uuid), prop, value);
        if (status != Abi.status.UNSUPPORTED) {
            Ctx.check(status, what);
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
        // Vanilla's Direction.fromYRot.
        return switch (Math.floorMod((int) Math.floor(getYaw() / 90.0 + 0.5), 4)) {
            case 0 -> org.bukkit.block.BlockFace.SOUTH;
            case 1 -> org.bukkit.block.BlockFace.WEST;
            case 2 -> org.bukkit.block.BlockFace.NORTH;
            default -> org.bukkit.block.BlockFace.EAST;
        };
    }

    @Override
    public org.bukkit.entity.Pose getPose() {
        return isSneaking() ? org.bukkit.entity.Pose.SNEAKING : org.bukkit.entity.Pose.STANDING;
    }

    /** Asleep in a bed: the entity's data has its {@code sleeping_pos} (living entities). */
    public boolean isSleeping() {
        return nbt().containsKey("sleeping_pos");
    }

    @Override
    public boolean isOnGround() {
        return prop(Abi.entity_prop.ON_GROUND, 0) != 0;
    }

    @Override
    public boolean isSneaking() {
        return prop(Abi.entity_prop.SNEAKING, 0) != 0;
    }

    public boolean isSprinting() {
        return prop(Abi.entity_prop.SPRINTING, 0) != 0;
    }

    @Override
    public int getFireTicks() {
        return (int) prop(Abi.entity_prop.FIRE_TICKS, 0);
    }

    @Override
    public void setFireTicks(int ticks) {
        setProp(Abi.entity_prop.FIRE_TICKS, ticks, "Entity.setFireTicks");
    }

    @Override
    public int getMaxFireTicks() {
        // Vanilla's getFireImmuneTicks: 20 for players, 1 for every other entity.
        return this instanceof org.bukkit.entity.Player ? 20 : 1;
    }

    @Override
    public int getFreezeTicks() {
        return (int) prop(Abi.entity_prop.FREEZE_TICKS, 0);
    }

    @Override
    public void setFreezeTicks(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("Freeze ticks cannot be less than 0");
        }
        setProp(Abi.entity_prop.FREEZE_TICKS, ticks, "Entity.setFreezeTicks");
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
        return prop(Abi.entity_prop.NO_GRAVITY, 0) == 0;
    }

    @Override
    public void setGravity(boolean gravity) {
        setProp(Abi.entity_prop.NO_GRAVITY, gravity ? 0 : 1, "Entity.setGravity");
    }

    @Override
    public boolean isSilent() {
        return prop(Abi.entity_prop.SILENT, 0) != 0;
    }

    @Override
    public void setSilent(boolean silent) {
        setProp(Abi.entity_prop.SILENT, silent ? 1 : 0, "Entity.setSilent");
    }

    @Override
    public boolean isGlowing() {
        return prop(Abi.entity_prop.GLOWING, 0) != 0;
    }

    @Override
    public void setGlowing(boolean glowing) {
        setProp(Abi.entity_prop.GLOWING, glowing ? 1 : 0, "Entity.setGlowing");
    }

    @Override
    public void setInvulnerable(boolean invulnerable) {
        setProp(Abi.entity_prop.INVULNERABLE, invulnerable ? 1 : 0, "Entity.setInvulnerable");
    }

    @Override
    public boolean isPersistent() {
        return prop(Abi.entity_prop.PERSISTENT, 0) != 0;
    }

    @Override
    public void setPersistent(boolean persistent) {
        setProp(Abi.entity_prop.PERSISTENT, persistent ? 1 : 0, "Entity.setPersistent");
    }

    @Override
    public boolean isCustomNameVisible() {
        return prop(Abi.entity_prop.CUSTOM_NAME_VISIBLE, 0) != 0;
    }

    @Override
    public void setCustomNameVisible(boolean flag) {
        setProp(Abi.entity_prop.CUSTOM_NAME_VISIBLE, flag ? 1 : 0, "Entity.setCustomNameVisible");
    }

    @Override
    public boolean isInvisible() {
        return prop(Abi.entity_prop.INVISIBLE, 0) != 0;
    }

    @Override
    public void setInvisible(boolean invisible) {
        setProp(Abi.entity_prop.INVISIBLE, invisible ? 1 : 0, "Entity.setInvisible");
    }

    @Override
    public int getTicksLived() {
        return (int) prop(Abi.entity_prop.TICKS_LIVED, 0);
    }

    @Override
    public void setTicksLived(int value) {
        if (value <= 0) {
            throw new IllegalArgumentException("Age value (" + value + ") must be positive");
        }
        setProp(Abi.entity_prop.TICKS_LIVED, value, "Entity.setTicksLived");
    }

    @Override
    public int getPortalCooldown() {
        return (int) prop(Abi.entity_prop.PORTAL_COOLDOWN, 0);
    }

    @Override
    public void setPortalCooldown(int cooldown) {
        if (cooldown < 0) {
            throw new IllegalArgumentException("Portal cooldown must not be negative");
        }
        setProp(Abi.entity_prop.PORTAL_COOLDOWN, cooldown, "Entity.setPortalCooldown");
    }

    @Override
    public boolean isInLava() {
        return getLocation().getBlock().getType() == org.bukkit.Material.LAVA;
    }

    @Override
    public boolean isInWorld() {
        return true;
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
        var s = Native.scratch();
        MemorySegment v = s.alloc(Abi.Vec3.SIZE);
        v.set(JAVA_DOUBLE, Abi.Vec3.x, velocity.getX());
        v.set(JAVA_DOUBLE, Abi.Vec3.y, velocity.getY());
        v.set(JAVA_DOUBLE, Abi.Vec3.z, velocity.getZ());
        Ctx.check(Host.entity_set_velocity(Ctx.current(), worldId(), s.uuid(uuid), v), "Entity.setVelocity");
    }

    @Override
    public boolean teleport(Location location) {
        return teleport(location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN);
    }

    @Override
    public boolean teleport(Location location, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        if (location == null) {
            return false;
        }
        Location to = location.clone();
        if (to.getWorld() == null) {
            to.setWorld(getWorld());
        }
        var s = Native.scratch();
        MemorySegment loc = s.alloc(Abi.Location.SIZE);
        Events.writeLocation(loc, 0, to);
        return Host.entity_teleport(Ctx.current(), worldId(), s.uuid(uuid), loc) == Abi.status.OK;
    }

    @Override
    public boolean teleport(Entity destination) {
        return teleport(destination.getLocation());
    }

    /**
     * Paper's asynchronous teleport: a player moves at once from any thread; another entity on
     * its world's owner (now when this callback is it, else in the world's next tick).
     */
    @Override
    public java.util.concurrent.CompletableFuture<Boolean> teleportAsync(Location location,
            org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause, io.papermc.paper.entity.TeleportFlag... flags) {
        if (this instanceof org.bukkit.entity.Player || (!Ctx.current().equals(MemorySegment.NULL) && ownsWorld())) {
            return java.util.concurrent.CompletableFuture.completedFuture(teleport(location, cause));
        }
        var future = new java.util.concurrent.CompletableFuture<Boolean>();
        Layer.server.scheduler.onWorld(worldId(), () -> {
            try {
                future.complete(teleport(location, cause));
            } catch (RuntimeException e) {
                future.completeExceptionally(e);
            }
        });
        return future;
    }

    /** Whether the running callback owns this entity's world. */
    private boolean ownsWorld() {
        MemorySegment out = Native.scratch().alloc(4);
        return Host.owner_world(Ctx.current(), out) == Abi.status.OK && out.get(JAVA_INT, 0) == worldId();
    }

    @Override
    public boolean teleport(Entity destination, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause cause) {
        return teleport(destination.getLocation(), cause);
    }

    /** Turns the entity (a teleport to where it is, riders and vehicle kept). */
    @Override
    public void setRotation(float yaw, float pitch) {
        Location at = getLocation();
        at.setYaw(yaw);
        at.setPitch(pitch);
        teleport(at, org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.PLUGIN,
                io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS,
                io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_VEHICLE);
    }

    @Override
    public void setRotation(io.papermc.paper.math.Angle yaw, io.papermc.paper.math.Angle pitch) {
        setRotation(yaw.degrees(), pitch.degrees());
    }

    @Override
    public void remove() {
        var s = Native.scratch();
        Ctx.check(Host.entity_remove(Ctx.current(), worldId(), s.uuid(uuid)), "Entity.remove");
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
        MemorySegment out = s.alloc(Abi.Uuid.SIZE);
        int status = Host.entity_vehicle(Ctx.current(), worldId(), s.uuid(uuid), out);
        UUID vehicle;
        if (status == Abi.status.NOT_FOUND) {
            vehicle = null;
        } else if (status == Abi.status.WRONG_OWNER) {
            // From another thread (as getPassengers): the vehicle last read on the world's thread.
            vehicle = lastVehicle;
        } else {
            Ctx.check(status, "Entity.getVehicle");
            vehicle = Native.uuid(out);
        }
        if (status != Abi.status.WRONG_OWNER) {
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
        return Host.entity_dismount(Ctx.current(), worldId(), s.uuid(uuid)) == Abi.status.OK;
    }

    @Override
    public boolean addPassenger(Entity passenger) {
        if (passenger == null || passenger.equals(this)) {
            return false;
        }
        var s = Native.scratch();
        MemorySegment rider = s.uuid(passenger.getUniqueId());
        return Host.entity_mount(Ctx.current(), worldId(), rider, s.uuid(uuid)) == Abi.status.OK;
    }

    @Override
    public boolean removePassenger(Entity passenger) {
        if (passenger == null || !this.equals(passenger.getVehicle())) {
            return false;
        }
        return passenger.leaveVehicle();
    }

    @Override
    public boolean eject() {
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
        eject();
        return passenger == null || addPassenger(passenger);
    }

    // ----- Names and messages

    @Override
    public String getName() {
        String custom = getCustomName();
        if (custom != null) {
            return custom;
        }
        StringBuilder b = new StringBuilder();
        for (String word : getType().name().toLowerCase(java.util.Locale.ROOT).split("_")) {
            if (!word.isEmpty()) {
                b.append(b.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return b.toString();
    }

    @Override
    public net.kyori.adventure.text.Component name() {
        net.kyori.adventure.text.Component custom = customName();
        return custom != null ? custom : net.kyori.adventure.text.Component.text(getName());
    }

    @Override
    public net.kyori.adventure.text.Component customName() {
        var s = Native.scratch();
        MemorySegment buf = s.strBuf(4096);
        int status = Host.entity_name(Ctx.current(), worldId(), s.uuid(uuid), buf);
        if (status == Abi.status.NOT_FOUND) {
            return null;
        }
        Ctx.check(status, "Entity.customName");
        return net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().deserialize(Native.string(buf, true));
    }

    @Override
    public void customName(net.kyori.adventure.text.Component name) {
        var s = Native.scratch();
        String json = name == null ? "" : Texts.json(name);
        Ctx.check(Host.entity_set_name(Ctx.current(), worldId(), s.uuid(uuid), s.str(json), Abi.text_format.JSON),
                "Entity.customName");
    }

    @Override
    @SuppressWarnings("deprecation")
    public String getCustomName() {
        net.kyori.adventure.text.Component c = customName();
        return c == null ? null : net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().serialize(c);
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
        var s = Native.scratch();
        String snbt = "{Tags:" + Snbt.write(new ArrayList<>(tags)) + "}";
        return Host.entity_nbt_merge(Ctx.current(), worldId(), s.uuid(uuid), s.str(snbt)) == Abi.status.OK;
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
        throw new UnsupportedOperationException("Cannot change op value for an entity");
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
    public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, String name, boolean value) {
        return entityPerm().addAttachment(plugin, name, value);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin) {
        return entityPerm().addAttachment(plugin);
    }

    @Override
    public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, String name, boolean value,
            int ticks) {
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
        return prop(Abi.entity_prop.MAX_HEALTH, 20);
    }

    /** As Paper: between 0 and the maximum health. */
    public void setHealth(double health) {
        if (health < 0 || health > getMaxHealth() || Double.isNaN(health)) {
            throw new IllegalArgumentException("Health value (" + health + ") must be between 0 and " + getMaxHealth());
        }
        setProp(Abi.entity_prop.HEALTH, health, "Damageable.setHealth");
    }

    /** The base of the {@code max_health} attribute; the health is capped to it. */
    @SuppressWarnings("removal")
    public void setMaxHealth(double health) {
        if (health <= 0) {
            throw new IllegalArgumentException("Max health amount (" + health + ") must be greater than 0");
        }
        setAttributeBase(org.bukkit.attribute.Attribute.MAX_HEALTH, health);
        if (getHealth() > health) {
            setProp(Abi.entity_prop.HEALTH, health, "Damageable.setMaxHealth");
        }
    }

    public double getAbsorptionAmount() {
        return prop(Abi.entity_prop.ABSORPTION, 0);
    }

    public void setAbsorptionAmount(double amount) {
        if (amount < 0 || !Double.isFinite(amount)) {
            throw new IllegalArgumentException("amount < 0 or non-finite");
        }
        setProp(Abi.entity_prop.ABSORPTION, amount, "LivingEntity.setAbsorptionAmount");
    }

    public int getRemainingAir() {
        return (int) prop(Abi.entity_prop.AIR, 300);
    }

    public void setRemainingAir(int ticks) {
        setProp(Abi.entity_prop.AIR, ticks, "LivingEntity.setRemainingAir");
    }

    public int getMaximumAir() {
        return 300;
    }

    public boolean hasAI() {
        return prop(Abi.entity_prop.NO_AI, 0) == 0;
    }

    public void setAI(boolean ai) {
        setProp(Abi.entity_prop.NO_AI, ai ? 0 : 1, "LivingEntity.setAI");
    }

    public boolean isCollidable() {
        return true;
    }

    public boolean addPotionEffect(org.bukkit.potion.PotionEffect effect) {
        var s = Native.scratch();
        int flags = (effect.isAmbient() ? Abi.effect_flag.AMBIENT : 0)
                | (effect.hasParticles() ? 0 : Abi.effect_flag.HIDE_PARTICLES)
                | (effect.hasIcon() ? 0 : Abi.effect_flag.HIDE_ICON);
        int duration = effect.isInfinite() ? -1 : effect.getDuration();
        return Host.entity_effect_add(Ctx.current(), worldId(), s.uuid(uuid), s.str(effect.getType().getKey().toString()),
                duration, effect.getAmplifier(), flags) == Abi.status.OK;
    }

    public boolean addPotionEffects(java.util.Collection<org.bukkit.potion.PotionEffect> effects) {
        boolean all = true;
        for (org.bukkit.potion.PotionEffect e : effects) {
            all &= addPotionEffect(e);
        }
        return all;
    }

    public void removePotionEffect(org.bukkit.potion.PotionEffectType type) {
        var s = Native.scratch();
        Host.entity_effect_remove(Ctx.current(), worldId(), s.uuid(uuid), s.str(type.getKey().toString()));
    }

    public boolean clearActivePotionEffects() {
        if (getActivePotionEffects().isEmpty()) {
            return false;
        }
        var s = Native.scratch();
        return Host.entity_effect_remove(Ctx.current(), worldId(), s.uuid(uuid), s.str("")) == Abi.status.OK;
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
                    out.add(new org.bukkit.potion.PotionEffect(type, duration, (int) number(m.get("amplifier")),
                            flag(m.get("ambient"), false), flag(m.get("show_particles"), true), flag(m.get("show_icon"), true)));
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
        var s = Native.scratch();
        MemorySegment base = s.alloc(8);
        MemorySegment value = s.alloc(8);
        if (Host.entity_attribute(Ctx.current(), worldId(), s.uuid(uuid), s.str(attribute.getKey().toString()), base, value)
                != Abi.status.OK) {
            return null;
        }
        return VAttribute.create(this, attribute);
    }

    /** The base and value of an attribute ({@link VAttribute}). */
    double[] attribute(org.bukkit.attribute.Attribute attribute) {
        var s = Native.scratch();
        MemorySegment base = s.alloc(8);
        MemorySegment value = s.alloc(8);
        Ctx.check(Host.entity_attribute(Ctx.current(), worldId(), s.uuid(uuid), s.str(attribute.getKey().toString()), base, value),
                "AttributeInstance.getValue");
        return new double[] {base.get(JAVA_DOUBLE, 0), value.get(JAVA_DOUBLE, 0)};
    }

    void setAttributeBase(org.bukkit.attribute.Attribute attribute, double value) {
        var s = Native.scratch();
        Ctx.check(Host.entity_attribute_set_base(Ctx.current(), worldId(), s.uuid(uuid), s.str(attribute.getKey().toString()), value),
                "AttributeInstance.setBaseValue");
    }

    /** The modifiers of an attribute as the host's JSON ({@code entity_attribute_modifiers}). */
    String attributeModifiers(org.bukkit.attribute.Attribute attribute) {
        long cap = 1024;
        while (true) {
            var s = Native.scratch();
            MemorySegment buf = s.strBuf(cap);
            Ctx.check(Host.entity_attribute_modifiers(Ctx.current(), worldId(), s.uuid(uuid), s.str(attribute.getKey().toString()),
                    buf), "AttributeInstance.getModifiers");
            String json = Native.string(buf, true);
            if (json != null) {
                return json;
            }
            cap = buf.get(JAVA_LONG, Abi.StrBuf.len);
        }
    }

    void attributeModifier(org.bukkit.attribute.Attribute attribute, org.bukkit.NamespacedKey id, double amount, int operation, boolean add) {
        var s = Native.scratch();
        int status = Host.entity_attribute_modifier(Ctx.current(), worldId(), s.uuid(uuid), s.str(attribute.getKey().toString()),
                s.str(id.toString()), amount, operation, add ? 1 : 0);
        if (add || status != Abi.status.NOT_FOUND) {
            Ctx.check(status, add ? "AttributeInstance.addModifier" : "AttributeInstance.removeModifier");
        }
    }

    // ----- Target of mobs (Mob.getTarget/setTarget: mob_target/mob_set_target, ABI 1.6)

    public org.bukkit.entity.LivingEntity getTarget() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(Abi.Uuid.SIZE);
        int status = Host.mob_target(Ctx.current(), worldId(), s.uuid(uuid), out);
        if (status != Abi.status.OK) {
            // None, not a mob, or read off the mob's world (an async task): no target.
            if (status != Abi.status.NOT_FOUND && status != Abi.status.INVALID_ARGUMENT
                    && status != Abi.status.WRONG_OWNER && Ctx.current().address() != 0) {
                Ctx.check(status, "Mob.getTarget");
            }
            return null;
        }
        return WorldEvents.entity(world, Native.uuid(out), null) instanceof org.bukkit.entity.LivingEntity l ? l : null;
    }

    public void setTarget(org.bukkit.entity.LivingEntity target) {
        UUID to = target == null ? new UUID(0, 0) : target.getUniqueId();
        var s = Native.scratch();
        int status = Host.mob_set_target(Ctx.current(), worldId(), s.uuid(uuid), s.uuid(to));
        if (status == Abi.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the mob's world (an async task, an event handler): the world takes it.
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                var t = Native.scratch();
                Host.mob_set_target(Ctx.current(), world, t.uuid(uuid), t.uuid(to));
            });
            return;
        }
        // ERROR: a plugin cancelled the target event; INVALID_ARGUMENT: a target it cannot attack.
        if (status != Abi.status.ERROR && status != Abi.status.INVALID_ARGUMENT && status != Abi.status.NOT_FOUND) {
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
        String snbt = nbt().containsKey("size") ? "{size:" + Math.max(0, Math.min(64, size)) + "}"
                : "{Size:" + Math.max(0, Math.min(126, size - 1)) + "}";
        Host.entity_nbt_merge(Ctx.current(), worldId(), s.uuid(uuid), s.str(snbt));
    }

    // ----- Options of living entities

    /** The equipment of a living entity (players override it with their inventory). */
    public org.bukkit.inventory.EntityEquipment getEquipment() {
        return VEquipment.of(this);
    }

    // ----- The item use of living entities (startUsingItem, stopUsingItem, completeUsingItem)

    /** The hand ({@code Abi.hand}) whose item this entity uses, -1 while it uses none. */
    private int itemUseHand() {
        return (int) prop(Abi.entity_prop.ITEM_USE_HAND, -1);
    }

    /**
     * Sets a property on the entity's world: now when the running callback owns it, else in the
     * world's next tick (Grim ends item use from the network threads).
     */
    private void setPropOnWorld(int prop, double value, String what) {
        var s = Native.scratch();
        int status = Host.entity_set(Ctx.current(), worldId(), s.uuid(uuid), prop, value);
        if (status == Abi.status.WRONG_OWNER || Ctx.current().address() == 0) {
            int world = worldId();
            Layer.server.scheduler.onWorld(world, () -> {
                var t = Native.scratch();
                Host.entity_set(Ctx.current(), world, t.uuid(uuid), prop, value);
            });
            return;
        }
        if (status != Abi.status.UNSUPPORTED) {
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
        return itemUseHand() == Abi.hand.OFF ? org.bukkit.inventory.EquipmentSlot.OFF_HAND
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
        return hand == Abi.hand.OFF ? equipment.getItemInOffHand() : equipment.getItemInMainHand();
    }

    public org.bukkit.inventory.ItemStack getItemInUse() {
        var item = getActiveItem();
        return item.isEmpty() ? null : item;
    }

    public int getActiveItemRemainingTime() {
        return (int) prop(Abi.entity_prop.ITEM_USE_REMAINING, 0);
    }

    public void setActiveItemRemainingTime(int ticks) {
        if (ticks < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        setPropOnWorld(Abi.entity_prop.ITEM_USE_REMAINING, ticks, "LivingEntity.setActiveItemRemainingTime");
    }

    public int getItemInUseTicks() {
        return getActiveItemRemainingTime();
    }

    public void setItemInUseTicks(int ticks) {
        setActiveItemRemainingTime(ticks);
    }

    public void startUsingItem(org.bukkit.inventory.EquipmentSlot hand) {
        int code = switch (hand) {
            case HAND -> Abi.hand.MAIN;
            case OFF_HAND -> Abi.hand.OFF;
            default -> throw new IllegalArgumentException(hand + " is not a hand");
        };
        setPropOnWorld(Abi.entity_prop.ITEM_USE_START, code, "LivingEntity.startUsingItem");
    }

    /** Vanilla's {@code stopUsingItem}: the use stops without the item's effect. */
    public void clearActiveItem() {
        setPropOnWorld(Abi.entity_prop.ITEM_USE_END, Abi.item_use_end.STOP, "LivingEntity.clearActiveItem");
    }

    /** Vanilla's {@code completeUsingItem}: the use finishes now (food is eaten). */
    public void completeUsingActiveItem() {
        setPropOnWorld(Abi.entity_prop.ITEM_USE_END, Abi.item_use_end.COMPLETE,
                "LivingEntity.completeUsingActiveItem");
    }

    /** Vanilla's {@code persistenceRequired}: the mob never despawns. */
    public boolean isPersistenceRequired() {
        return prop(Abi.entity_prop.PERSISTENT, 0) != 0;
    }

    public void setPersistenceRequired(boolean required) {
        setProp(Abi.entity_prop.PERSISTENT, required ? 1 : 0, "Mob.setPersistenceRequired");
    }

    /** A mob picks up items (NBT CanPickUpLoot). */
    public boolean getCanPickupItems() {
        Object v = nbt().get("CanPickUpLoot");
        return Boolean.TRUE.equals(v) || number(v) != 0;
    }

    public void setCanPickupItems(boolean pickup) {
        mergeNbt("{CanPickUpLoot:" + pickup + "}");
    }

    /** Vanilla's invulnerability after a hit is 20 ticks for every living entity. */
    public int getMaximumNoDamageTicks() {
        return 20;
    }

    public void setMaximumNoDamageTicks(int ticks) {
        if (ticks != 20) {
            throw new UnsupportedOperationException("Soulshale: LivingEntity.setMaximumNoDamageTicks is not implemented yet"
                    + " (only Vanilla's 20 ticks)");
        }
    }

    /** Every entity is shown to every player that tracks it (per-player hiding is not there yet). */
    @Override
    public boolean isVisibleByDefault() {
        return true;
    }

    @Override
    public void setVisibleByDefault(boolean visible) {
        if (!visible) {
            throw new UnsupportedOperationException("Soulshale: Entity.setVisibleByDefault(false) is not implemented yet");
        }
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

    private void mergeNbt(String snbt) {
        var s = Native.scratch();
        Host.entity_nbt_merge(Ctx.current(), worldId(), s.uuid(uuid), s.str(snbt));
    }

    @SuppressWarnings("unchecked")
    public org.bukkit.inventory.meta.FireworkMeta getFireworkMeta() {
        Object item = nbt().get("FireworksItem");
        VItemStack stack = item instanceof java.util.Map<?, ?> m ? VItemStack.fromSnbt(Snbt.write(m)) : VItemStack.empty();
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
