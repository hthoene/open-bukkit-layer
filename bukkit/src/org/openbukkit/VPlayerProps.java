// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.JAVA_INT;

import java.lang.foreign.MemorySegment;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/** A player's properties as the server keeps them (read, cached and written), its statistics, food, experience and hands. */
public abstract class VPlayerProps extends org.bukkit.craftbukkit.entity.CraftPlayer implements Player {
    protected VPlayerProps(VWorld world, UUID uuid) {
        super(world, uuid);
    }

    volatile String name;

    /** Re-declared with Player's return type: {@link VPlayer} implements it. */
    @Override
    public abstract org.bukkit.entity.Player.Spigot spigot();

    /** What the server knows about the player (on any thread); null while it is in no world. */
    MemorySegment info() {
        var s = Native.scratch();
        MemorySegment info = s.alloc(SoulPlayers.PlayerInfo.SIZE);
        info.set(JAVA_INT, SoulPlayers.PlayerInfo.size, (int) SoulPlayers.PlayerInfo.SIZE);
        return SoulPlayers.info(Native.plugin, s.uuid(uuid), info) == SoulCore.status.OK ? info : null;
    }

    /** What the client last reported in {@code client_information}; null before it said. */
    volatile ClientEvents.Options clientOptions;

    ClientEvents.Options options() {
        ClientEvents.Options o = clientOptions;
        return o == null ? ClientEvents.Options.DEFAULT : o;
    }

    // Food regeneration and starvation rates (soulshale.entities 1.3); a server without them runs
    // Vanilla's fixed 10, 80 and 80 ticks.

    /**
     * Whether the server keeps per-player food rates (asked once the first rate is used), and
     * their properties (soulshale.entities 1.3, newer than the generated bindings).
     */
    private static final class FoodRates {
        static final boolean ON =
                !Native.table(SoulEntities.NAME, SoulEntities.MAJOR, 3).equals(MemorySegment.NULL);
        static final int SATURATED = 80;
        static final int UNSATURATED = 81;
        static final int STARVATION = 82;
    }

    @Override
    public int getSaturatedRegenRate() {
        return foodRate(FoodRates.SATURATED, 10);
    }

    @Override
    public void setSaturatedRegenRate(int ticks) {
        setFoodRate(FoodRates.SATURATED, ticks, 10, "HumanEntity.setSaturatedRegenRate");
    }

    @Override
    public int getUnsaturatedRegenRate() {
        return foodRate(FoodRates.UNSATURATED, 80);
    }

    @Override
    public void setUnsaturatedRegenRate(int ticks) {
        setFoodRate(FoodRates.UNSATURATED, ticks, 80, "HumanEntity.setUnsaturatedRegenRate");
    }

    @Override
    public int getStarvationRate() {
        return foodRate(FoodRates.STARVATION, 80);
    }

    @Override
    public void setStarvationRate(int ticks) {
        setFoodRate(FoodRates.STARVATION, ticks, 80, "HumanEntity.setStarvationRate");
    }

    private int foodRate(int prop, int vanilla) {
        return FoodRates.ON ? (int) get(prop) : vanilla;
    }

    private void setFoodRate(int prop, int ticks, int vanilla, String what) {
        if (FoodRates.ON) {
            set(prop, Math.max(ticks, 0));
        } else if (ticks != vanilla) {
            throw new UnsupportedOperationException(
                    "Open Bukkit Layer: " + what + " is not implemented yet (only Vanilla's " + vanilla + " ticks)");
        }
    }

    @Override
    public void resetPlayerTime() {
        setPlayerTime(0, true);
    }

    @Override
    public void resetPlayerWeather() {
        if (getPlayerWeather() != null) {
            set(SoulEntities.prop.PLAYER_WEATHER, 0);
        }
    }

    /**
     * Set when the quit event starts: the world has let the player go while the quit handlers run,
     * and tasks on other threads (AuthMe's restore after quit) still see the player online.
     */
    volatile boolean leaving;
    /**
     * The last value read per property. While the player's own action fires an event (breaking,
     * placing, using), the core lends the player out and its properties cannot be read; handlers
     * then see the last known value (Vanilla's defaults before the first read).
     */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Double> lastProps =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** Vanilla's values of a new player, for properties not read yet. */
    private static final java.util.Map<Integer, Double> PROP_DEFAULTS = java.util.Map.of(
            SoulEntities.prop.HEALTH,
            20.0,
            SoulEntities.prop.MAX_HEALTH,
            20.0,
            SoulEntities.prop.PLAYER_FOOD,
            20.0,
            SoulEntities.prop.PLAYER_SATURATION,
            5.0,
            SoulEntities.prop.PLAYER_FLY_SPEED,
            0.05,
            SoulEntities.prop.PLAYER_WALK_SPEED,
            0.1,
            SoulEntities.prop.AIR,
            300.0);

    private double lastProp(int prop) {
        Double last = lastProps.get(prop);
        return last != null ? last : PROP_DEFAULTS.getOrDefault(prop, 0.0);
    }

    /** Values set where the world could not be written (plugin commands, other threads), until the world takes them. */
    private final java.util.concurrent.ConcurrentHashMap<Integer, Double> pendingProps =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** A property the server may lack: where it cannot be read now (an async task), the last value read, else {@code fallback}. */
    double get(int prop, double fallback) {
        Double pending = pendingProps.get(prop);
        if (pending != null) {
            return pending;
        }
        Native.scratch();
        int[] status = new int[1];
        double v = Api.prop(uuid, prop, status);
        if (status[0] == SoulCore.status.OK) {
            lastProps.put(prop, v);
            return v;
        }
        Double last = lastProps.get(prop);
        return last != null ? last : fallback;
    }

    double get(int prop) {
        Double pending = pendingProps.get(prop);
        if (pending != null) {
            return pending;
        }
        Native.scratch();
        int[] status = new int[1];
        double v = Api.prop(uuid, prop, status);
        if (status[0] == SoulCore.status.OK) {
            lastProps.put(prop, v);
            return v;
        }
        // INVALID_ARGUMENT: in the event of its own action (a move, a click) the player is not
        // readable as a player. NOT_FOUND: the player is in no world right now (left or leaving,
        // dead and not respawned, between worlds); Paper's player object still answers then
        // (WorldGuard's heal flag reads the health of every online player in a sync task).
        if (status[0] == SoulCore.status.INVALID_ARGUMENT
                || status[0] == SoulCore.status.NOT_FOUND
                || (Events.depth > 0 || leaving || !isOnline()) && status[0] == SoulCore.status.WRONG_OWNER) {
            return lastProp(prop);
        }
        if (status[0] == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the player's world (a plugin command, an async task): the last value read.
            return lastProp(prop);
        }
        Ctx.check(status[0], "Player property " + prop);
        return 0;
    }

    void set(int prop, double value) {
        set(prop, value, false);
    }

    /** Sets a property; {@code refusable}: a refusal of the server (a cancelled event) is no error. */
    void set(int prop, double value, boolean refusable) {
        int w = worldId();
        Native.scratch();
        int status = Api.setProp(uuid, prop, value);
        if (status == SoulCore.status.WRONG_OWNER || Ctx.current().address() == 0) {
            // Not on the player's world (a plugin command, an async task): the world takes the
            // change in its next tick; until then the getters see the new value.
            Double mine = value;
            pendingProps.put(prop, mine);
            lastProps.put(prop, value);
            Layer.server.scheduler.onWorld(w, () -> {
                try {
                    if (isOnline()) {
                        Native.scratch();
                        Ctx.check(Api.setProp(uuid, prop, value), "Player property " + prop);
                    }
                } finally {
                    pendingProps.remove(prop, mine);
                }
            });
            return;
        }
        if (status == SoulCore.status.NOT_FOUND) {
            // A player in no world right now: left or leaving (AuthMe restores its flight in the
            // quit event or a task after it), dead and not respawned, between worlds. The change
            // is kept for the getters, as Paper's player object keeps it.
            lastProps.put(prop, value);
            return;
        }
        if (refusable && status == SoulCore.status.ERROR) {
            return;
        }
        if (status == SoulCore.status.INVALID_ARGUMENT) {
            // a value the server refuses (negative no-damage ticks): Paper's field takes it
            lastProps.put(prop, value);
            return;
        }
        Ctx.check(status, "Player property " + prop);
    }

    // ----- Statistics

    private int statistic(String criteria) {
        if (Ctx.asyncTask()) {
            // Paper reads the statistics from any thread (placeholders of leaderboards in async
            // tasks): the player's world answers here.
            return Layer.server.scheduler.onWorldAndWait(worldId(), () -> statistic(criteria));
        }
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(
                SoulPlayers.statistic(Ctx.current(), s.uuid(uuid), s.str(criteria), out),
                "Player statistic " + criteria);
        return out.get(JAVA_INT, 0);
    }

    private void statistic(String criteria, int value) {
        if (value < 0) {
            throw new IllegalArgumentException("Value must be greater than or equal to 0");
        }
        write(
                () -> {
                    var s = Native.scratch();
                    return SoulPlayers.set_statistic(Ctx.current(), s.uuid(uuid), s.str(criteria), value);
                },
                "Player statistic " + criteria);
    }

    private void add(String criteria, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        statistic(criteria, (int) Math.min(Integer.MAX_VALUE, (long) statistic(criteria) + amount));
    }

    private void subtract(String criteria, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be greater than 0");
        }
        statistic(criteria, statistic(criteria) - amount);
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic) {
        return statistic(VStatistics.criteria(statistic));
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        return statistic(VStatistics.criteria(statistic, material));
    }

    @Override
    public int getStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        return statistic(VStatistics.criteria(statistic, entityType));
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, int newValue) {
        statistic(VStatistics.criteria(statistic), newValue);
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int newValue) {
        statistic(VStatistics.criteria(statistic, material), newValue);
    }

    @Override
    public void setStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int newValue) {
        statistic(VStatistics.criteria(statistic, entityType), newValue);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic) {
        add(VStatistics.criteria(statistic), 1);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, int amount) {
        add(VStatistics.criteria(statistic), amount);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        add(VStatistics.criteria(statistic, material), 1);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int amount) {
        add(VStatistics.criteria(statistic, material), amount);
    }

    @Override
    public void incrementStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        add(VStatistics.criteria(statistic, entityType), 1);
    }

    @Override
    public void incrementStatistic(
            org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int amount) {
        add(VStatistics.criteria(statistic, entityType), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic) {
        subtract(VStatistics.criteria(statistic), 1);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, int amount) {
        subtract(VStatistics.criteria(statistic), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material) {
        subtract(VStatistics.criteria(statistic, material), 1);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.Material material, int amount) {
        subtract(VStatistics.criteria(statistic, material), amount);
    }

    @Override
    public void decrementStatistic(org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType) {
        subtract(VStatistics.criteria(statistic, entityType), 1);
    }

    @Override
    public void decrementStatistic(
            org.bukkit.Statistic statistic, org.bukkit.entity.EntityType entityType, int amount) {
        subtract(VStatistics.criteria(statistic, entityType), amount);
    }

    // ----- Food, experience, hands

    @Override
    public float getSaturation() {
        return (float) get(SoulEntities.prop.PLAYER_SATURATION);
    }

    @Override
    public void setSaturation(float value) {
        set(SoulEntities.prop.PLAYER_SATURATION, Math.max(0, Math.min(value, getFoodLevel())));
    }

    @Override
    public float getExhaustion() {
        return (float) get(SoulEntities.prop.PLAYER_EXHAUSTION);
    }

    @Override
    public void setExhaustion(float value) {
        set(SoulEntities.prop.PLAYER_EXHAUSTION, Math.max(0, Math.min(value, 40)));
    }

    @Override
    public void setLevel(int level) {
        set(SoulEntities.prop.PLAYER_XP_LEVEL, Math.max(0, level));
    }

    @Override
    public void setExp(float exp) {
        if (exp < 0 || exp > 1) {
            throw new IllegalArgumentException("Experience progress must be between 0.0 and 1.0 (" + exp + ")");
        }
        set(SoulEntities.prop.PLAYER_XP_PROGRESS, exp);
    }

    /** Points from a level to the next (Vanilla's getXpNeededForNextLevel). */
    private static int xpNeeded(int level) {
        return level >= 30 ? 112 + (level - 30) * 9 : level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    @Override
    public int getExpToLevel() {
        return xpNeeded(getLevel());
    }

    /** Vanilla's giveExperiencePoints: level and progress, and the death screen score grows by the points. */
    @Override
    public void giveExp(int amount, boolean applyMending) {
        if (amount != 0) {
            setDeathScreenScore(getDeathScreenScore() + amount);
        }
        int level = getLevel();
        float progress = getExp() + (float) amount / xpNeeded(level);
        while (progress < 0) {
            float points = progress * xpNeeded(level);
            if (level > 0) {
                level--;
                progress = 1 + points / xpNeeded(level);
            } else {
                progress = 0;
            }
        }
        while (progress >= 1) {
            progress = (progress - 1) * xpNeeded(level);
            level++;
            progress /= xpNeeded(level);
        }
        setLevel(level);
        set(SoulEntities.prop.PLAYER_XP_PROGRESS, progress);
    }

    @Override
    public void giveExpLevels(int amount) {
        int level = getLevel() + amount;
        if (level < 0) {
            setLevel(0);
            set(SoulEntities.prop.PLAYER_XP_PROGRESS, 0);
        } else {
            setLevel(level);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public org.bukkit.inventory.ItemStack getItemInHand() {
        return getInventory().getItemInMainHand();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void setItemInHand(org.bukkit.inventory.ItemStack item) {
        getInventory().setItemInMainHand(item);
    }

    @Override
    public org.bukkit.inventory.MainHand getMainHand() {
        return options().mainHand();
    }

    @Override
    public void updateInventory() {
        // The server keeps the client's inventory in sync after every change a plugin makes.
    }

    @Override
    public String getScoreboardEntryName() {
        return name;
    }

    @Override
    public void remove() {
        throw new UnsupportedOperationException("Calling Entity#remove on players produces undefined (bad) behavior");
    }

    /** CraftBukkit's {@code getPlayerTime}: the world's time plus the offset, or its day start plus it. */
    @Override
    public long getPlayerTime() {
        long time = getWorld().getFullTime();
        long offset = getPlayerTimeOffset();
        return isPlayerTimeRelative() ? time + offset : time - Math.floorMod(time, 24000L) + offset;
    }

    @Override
    public int getPing() {
        MemorySegment info = info();
        return info == null ? 0 : info.get(JAVA_INT, SoulPlayers.PlayerInfo.ping);
    }

    @Override
    public int getProtocolVersion() {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        Ctx.check(SoulNetwork.protocol_version(Native.plugin, out), "Player.getProtocolVersion");
        return out.get(JAVA_INT, 0);
    }
}
