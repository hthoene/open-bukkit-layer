// SPDX-License-Identifier: GPL-3.0-only
package dev.vanillite.bukkit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.vanillite.jvm.Native;
import dev.vanillite.jvm.abi.Abi;
import dev.vanillite.jvm.abi.Host;
import java.lang.invoke.MethodHandle;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarFlag;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.KeyedBossBar;
import org.bukkit.entity.Player;

/**
 * A custom boss bar of the server ({@code /bossbar}) by key: a live view of Vanillite's boss bar,
 * as CraftBukkit's keyed boss bars are. The progress is the value over the maximum. Flags are kept
 * here only (Vanilla's custom boss bars have none) and do not reach the clients.
 */
public abstract class VBossBar implements KeyedBossBar {
    private static final MethodHandle NEW = Impl.constructor(VBossBar.class, NamespacedKey.class);
    private static final Map<NamespacedKey, Set<BarFlag>> FLAGS = new ConcurrentHashMap<>();
    private final NamespacedKey key;

    protected VBossBar(NamespacedKey key) {
        this.key = key;
    }

    private static KeyedBossBar create(NamespacedKey key) {
        try {
            return (VBossBar) NEW.invokeExact(key);
        } catch (Throwable t) {
            throw Native.rethrow(t);
        }
    }

    /** The boss bars of the server ({@code Server.getBossBars}). */
    static Iterator<KeyedBossBar> all() {
        String json = VScoreboard.read((s, buf) -> Host.bossbar_list(Native.plugin, buf));
        List<KeyedBossBar> bars = new ArrayList<>();
        if (json != null) {
            for (JsonElement e : JsonParser.parseString(json).getAsJsonArray()) {
                NamespacedKey k = NamespacedKey.fromString(e.getAsString());
                if (k != null) {
                    bars.add(create(k));
                }
            }
        }
        return bars.iterator();
    }

    /** A boss bar by key; null when there is none ({@code Server.getBossBar}). */
    static KeyedBossBar get(NamespacedKey key) {
        return info(key) == null ? null : create(key);
    }

    /** Creates a boss bar ({@code Server.createBossBar}). */
    static KeyedBossBar create(NamespacedKey key, String title, BarColor color, BarStyle style, BarFlag... flags) {
        var s = Native.scratch();
        int st = Host.bossbar_create(Native.plugin, s.str(key.toString()), s.str(Texts.legacyJson(title == null ? "" : title)),
                Abi.text_format.JSON);
        if (st != Abi.status.OK) {
            throw new IllegalArgumentException("Boss bar " + key + " already exists");
        }
        Set<BarFlag> set = java.util.Collections.synchronizedSet(EnumSet.noneOf(BarFlag.class));
        set.addAll(List.of(flags));
        FLAGS.put(key, set);
        VBossBar bar = (VBossBar) create(key);
        bar.setColor(color);
        bar.setStyle(style);
        return bar;
    }

    /** Removes a boss bar ({@code Server.removeBossBar}); false when there is none. */
    static boolean remove(NamespacedKey key) {
        FLAGS.remove(key);
        var s = Native.scratch();
        return Host.bossbar_remove(Native.plugin, s.str(key.toString())) == Abi.status.OK;
    }

    private static JsonObject info(NamespacedKey key) {
        String json = VScoreboard.read((s, buf) -> Host.bossbar_info(Native.plugin, s.str(key.toString()), buf));
        return json == null ? null : JsonParser.parseString(json).getAsJsonObject();
    }

    private JsonObject info() {
        JsonObject o = info(key);
        if (o == null) {
            throw new IllegalStateException("Boss bar " + key + " was removed");
        }
        return o;
    }

    private void set(int prop, long value) {
        var s = Native.scratch();
        Host.bossbar_set(Native.plugin, s.str(key.toString()), prop, value);
    }

    private void player(UUID player, boolean show) {
        var s = Native.scratch();
        Host.bossbar_player(Native.plugin, s.str(key.toString()), s.uuid(player), show ? 1 : 0);
    }

    @Override
    public NamespacedKey getKey() {
        return key;
    }

    @Override
    public String getTitle() {
        return LegacyComponentSerializer.legacySection()
                .serialize(GsonComponentSerializer.gson().deserializeFromTree(info().get("name")));
    }

    @Override
    public void setTitle(String title) {
        var s = Native.scratch();
        Host.bossbar_set_name(Native.plugin, s.str(key.toString()), s.str(Texts.legacyJson(title == null ? "" : title)),
                Abi.text_format.JSON);
    }

    @Override
    public BarColor getColor() {
        return BarColor.values()[info().get("color").getAsInt()];
    }

    @Override
    public void setColor(BarColor color) {
        set(Abi.bossbar_prop.COLOR, color.ordinal());
    }

    @Override
    public BarStyle getStyle() {
        return BarStyle.values()[info().get("style").getAsInt()];
    }

    @Override
    public void setStyle(BarStyle style) {
        set(Abi.bossbar_prop.STYLE, style.ordinal());
    }

    private Set<BarFlag> flags() {
        return FLAGS.computeIfAbsent(key, k -> java.util.Collections.synchronizedSet(EnumSet.noneOf(BarFlag.class)));
    }

    @Override
    public void addFlag(BarFlag flag) {
        flags().add(flag);
    }

    @Override
    public void removeFlag(BarFlag flag) {
        flags().remove(flag);
    }

    @Override
    public boolean hasFlag(BarFlag flag) {
        return flags().contains(flag);
    }

    @Override
    public double getProgress() {
        JsonObject o = info();
        return o.get("value").getAsDouble() / Math.max(1, o.get("max").getAsInt());
    }

    @Override
    public void setProgress(double progress) {
        if (progress < 0.0 || progress > 1.0) {
            throw new IllegalArgumentException("Progress must be between 0.0 and 1.0 (" + progress + ")");
        }
        set(Abi.bossbar_prop.VALUE, Math.round(progress * Math.max(1, info().get("max").getAsInt())));
    }

    @Override
    public void addPlayer(Player player) {
        player(player.getUniqueId(), true);
    }

    @Override
    public void removePlayer(Player player) {
        player(player.getUniqueId(), false);
    }

    private List<UUID> shown() {
        List<UUID> out = new ArrayList<>();
        for (JsonElement e : info().getAsJsonArray("players")) {
            out.add(UUID.fromString(e.getAsString()));
        }
        return out;
    }

    @Override
    public void removeAll() {
        for (UUID id : shown()) {
            player(id, false);
        }
    }

    @Override
    public List<Player> getPlayers() {
        List<Player> out = new ArrayList<>();
        for (UUID id : shown()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    @Override
    public boolean isVisible() {
        return info().get("visible").getAsBoolean();
    }

    @Override
    public void setVisible(boolean visible) {
        set(Abi.bossbar_prop.VISIBLE, visible ? 1 : 0);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void show() {
        setVisible(true);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void hide() {
        setVisible(false);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof VBossBar b && b.key.equals(key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }
}
