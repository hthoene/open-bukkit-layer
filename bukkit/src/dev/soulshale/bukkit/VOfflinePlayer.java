// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.*;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.util.Map;
import java.util.UUID;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/** A player who is not online (known by UUID, maybe by name). */
public abstract class VOfflinePlayer implements OfflinePlayer {
    private static final MethodHandle NEW = Impl.constructor(VOfflinePlayer.class, UUID.class, String.class);

    private final UUID uuid;
    private final String name;

    protected VOfflinePlayer(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    static VOfflinePlayer create(UUID uuid, String name) {
        try {
            return (VOfflinePlayer) NEW.invokeExact(uuid, name);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    @Override
    public com.destroystokyo.paper.profile.PlayerProfile getPlayerProfile() {
        return VProfile.create(getUniqueId(), getName());
    }

    @Override
    public String getName() {
        Player p = getPlayer();
        return p != null ? p.getName() : name;
    }

    @Override
    public boolean isOnline() {
        return Layer.server.players.containsKey(uuid);
    }

    @Override
    public boolean isConnected() {
        return isOnline();
    }

    @Override
    public Player getPlayer() {
        return Layer.server.players.get(uuid);
    }

    @Override
    public boolean hasPlayedBefore() {
        long[] t = playTimes(uuid);
        return t != null && t[0] != 0;
    }

    @Override
    public boolean isBanned() {
        return onList(SsServer.access_list.BAN, uuid, name);
    }

    @Override
    public boolean isWhitelisted() {
        return whitelisted(uuid);
    }

    /** Whether the player is on the whitelist itself (Paper's), not whether it may join (an operator, the whitelist off). */
    static boolean whitelisted(UUID uuid) {
        boolean[] found = {false};
        Native.scratch();
        Native.forEach(sink -> SsServer.access_list(Native.plugin, SsServer.access_list.WHITELIST, sink),
                item -> found[0] |= uuid.equals(Native.uuid(item)));
        return found[0];
    }

    @Override
    public void setWhitelisted(boolean value) {
        setOnList(SsServer.access_list.WHITELIST, uuid, getName(), value, "");
    }

    /** Whether a player is on one of the server's access lists ({@link SsServer.access_list}). */
    static boolean onList(int list, UUID uuid, String name) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(4);
        return SsServer.access_get(Native.plugin, list, s.uuid(uuid), s.str(name == null ? "" : name), out) == SsCore.status.OK
                && out.get(JAVA_INT, 0) != 0;
    }

    /** Adds a player (or an address, by name) to an access list or removes it, as the server's commands do. */
    static void setOnList(int list, UUID uuid, String name, boolean on, String reason) {
        Ctx.check(Api.accessSet(list, uuid, name, on, reason), "access list");
    }

    @SuppressWarnings("unchecked")
    static <E extends org.bukkit.BanEntry<? super com.destroystokyo.paper.profile.PlayerProfile>> E ban(OfflinePlayer player,
            String reason, java.util.Date expires, String source) {
        return (E) VBanEntry.player(player.getUniqueId(), player.getName(), reason, expires, source);
    }

    @Override
    public <E extends org.bukkit.BanEntry<? super com.destroystokyo.paper.profile.PlayerProfile>> E ban(String reason,
            java.util.Date expires, String source) {
        return ban(this, reason, expires, source);
    }

    @Override
    public <E extends org.bukkit.BanEntry<? super com.destroystokyo.paper.profile.PlayerProfile>> E ban(String reason,
            java.time.Instant expires, String source) {
        return ban(reason, expires == null ? null : java.util.Date.from(expires), source);
    }

    @Override
    public <E extends org.bukkit.BanEntry<? super com.destroystokyo.paper.profile.PlayerProfile>> E ban(String reason,
            java.time.Duration duration, String source) {
        return ban(reason, duration == null ? null : java.util.Date.from(java.time.Instant.now().plus(duration)), source);
    }

    /** Where the player died last, from the saved data of the player. */
    @Override
    public org.bukkit.Location getLastDeathLocation() {
        Player online = getPlayer();
        if (online != null) {
            return online.getLastDeathLocation();
        }
        var s = Native.scratch();
        if (SsPlayers.saved_data(Native.plugin, s.uuid(uuid), Native.sink(s)) != SsCore.status.OK) {
            return null;
        }
        return BinaryNbt.read(Native.sunkBytes()).get("LastDeathLocation") instanceof Map<?, ?> m ? VEntityLiving.globalPos(m) : null;
    }

    @Override
    public boolean isOp() {
        return onList(SsServer.access_list.OPERATOR, uuid, name);
    }

    @Override
    public long getFirstPlayed() {
        return playTime(uuid, 1);
    }

    @Override
    public long getLastPlayed() {
        return playTime(uuid, 2);
    }

    @Override
    public long getLastLogin() {
        return playTime(uuid, 3);
    }

    @Override
    public long getLastSeen() {
        return playTime(uuid, 4);
    }

    /**
     * When a player played ({@code players.play_times}): played before (0 or 1), first played, last played, last login,
     * last seen in milliseconds; null for a player that never played.
     */
    static long[] playTimes(UUID uuid) {
        var s = Native.scratch();
        MemorySegment out = s.alloc(SsPlayers.PlayTimes.SIZE);
        out.set(JAVA_INT, SsPlayers.PlayTimes.size, (int) SsPlayers.PlayTimes.SIZE);
        if (SsPlayers.play_times(Native.plugin, s.uuid(uuid), out) != SsCore.status.OK) {
            return null;
        }
        return new long[] {
            out.get(JAVA_INT, SsPlayers.PlayTimes.played_before),
            out.get(JAVA_LONG, SsPlayers.PlayTimes.first_played),
            out.get(JAVA_LONG, SsPlayers.PlayTimes.last_played),
            out.get(JAVA_LONG, SsPlayers.PlayTimes.last_login),
            out.get(JAVA_LONG, SsPlayers.PlayTimes.last_seen),
        };
    }

    /** One of {@link #playTimes}, 0 for a player that never played. */
    static long playTime(UUID uuid, int index) {
        long[] t = playTimes(uuid);
        return t == null ? 0 : t[index];
    }

    @Override
    public Map<String, Object> serialize() {
        return Map.of("UUID", uuid.toString());
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof OfflinePlayer p && p.getUniqueId().equals(uuid);
    }

    @Override
    public int hashCode() {
        return uuid.hashCode();
    }

    @Override
    public String toString() {
        return "CraftOfflinePlayer[UUID=" + uuid + "]";
    }
}
