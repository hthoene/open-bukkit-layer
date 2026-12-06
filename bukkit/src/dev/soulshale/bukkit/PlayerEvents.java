// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBedLeaveEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerSpawnChangeEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.EquipmentSlot;

import static dev.soulshale.bukkit.Events.str;
import static dev.soulshale.bukkit.Events.uuid;
import static dev.soulshale.bukkit.Events.world;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native player events → Bukkit events: sneaking, sprinting, flying, the held slot, eating and
 * drinking, swapping hands, kicks, statistics, resource pack answers, experience from orbs,
 * attacks, beds and respawn points, world and game mode changes, advancements.
 */
final class PlayerEvents {
    private PlayerEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(PlayerToggleSneakEvent.class, SsEvents.event.PLAYER_TOGGLE_SNEAK);
        m.put(PlayerToggleSprintEvent.class, SsEvents.event.PLAYER_TOGGLE_SPRINT);
        m.put(PlayerToggleFlightEvent.class, SsEvents.event.PLAYER_TOGGLE_FLIGHT);
        m.put(PlayerItemHeldEvent.class, SsEvents.event.PLAYER_ITEM_HELD);
        m.put(PlayerItemConsumeEvent.class, SsEvents.event.PLAYER_ITEM_CONSUME);
        m.put(PlayerKickEvent.class, SsEvents.event.PLAYER_KICK);
        m.put(PlayerStatisticIncrementEvent.class, SsEvents.event.PLAYER_STATISTIC);
        m.put(PlayerResourcePackStatusEvent.class, SsEvents.event.PLAYER_RESOURCE_PACK);
        m.put(PlayerSwapHandItemsEvent.class, SsEvents.event.PLAYER_SWAP_HANDS);
        m.put(PlayerExpChangeEvent.class, SsEvents.event.PLAYER_EXP_CHANGE);
        m.put(PrePlayerAttackEntityEvent.class, SsEvents.event.PLAYER_ATTACK_ENTITY);
        m.put(PlayerBedEnterEvent.class, SsEvents.event.PLAYER_BED_ENTER);
        m.put(PlayerBedLeaveEvent.class, SsEvents.event.PLAYER_BED_LEAVE);
        m.put(PlayerSpawnChangeEvent.class, SsEvents.event.PLAYER_SPAWN_CHANGE);
        m.put(PlayerChangedWorldEvent.class, SsEvents.event.PLAYER_CHANGE_WORLD);
        m.put(PlayerGameModeChangeEvent.class, SsEvents.event.PLAYER_GAME_MODE_CHANGE);
        m.put(PlayerAdvancementDoneEvent.class, SsEvents.event.PLAYER_ADVANCEMENT_DONE);
        m.put(io.papermc.paper.event.player.PlayerCustomClickEvent.class, SsEvents.event.PLAYER_CUSTOM_CLICK);
    }

    private static VPlayer player(MemorySegment e, long offset) {
        return Layer.server.players.get(uuid(e, offset));
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.PLAYER_TOGGLE_SNEAK, SsEvents.event.PLAYER_TOGGLE_SPRINT, SsEvents.event.PLAYER_TOGGLE_FLIGHT ->
                    toggle(kind, h.reinterpret(SsEvents.PlayerToggleEvent.SIZE));
            case SsEvents.event.PLAYER_ITEM_HELD -> held(h.reinterpret(SsEvents.ItemHeldEvent.SIZE));
            case SsEvents.event.PLAYER_ITEM_CONSUME -> consume(h.reinterpret(SsEvents.PlayerItemEvent.SIZE));
            case SsEvents.event.PLAYER_KICK -> kick(h.reinterpret(SsEvents.KickEvent.SIZE));
            case SsEvents.event.PLAYER_STATISTIC -> statistic(h.reinterpret(SsEvents.StatisticEvent.SIZE));
            case SsEvents.event.PLAYER_RESOURCE_PACK -> pack(h.reinterpret(SsEvents.ResourcePackEvent.SIZE));
            case SsEvents.event.PLAYER_SWAP_HANDS -> swap(h.reinterpret(SsEvents.SwapHandsEvent.SIZE));
            case SsEvents.event.PLAYER_EXP_CHANGE -> exp(h.reinterpret(SsEvents.ExpChangeEvent.SIZE));
            case SsEvents.event.PLAYER_ATTACK_ENTITY -> attack(h.reinterpret(SsEvents.InteractEntityEvent.SIZE));
            case SsEvents.event.PLAYER_BED_ENTER, SsEvents.event.PLAYER_BED_LEAVE, SsEvents.event.PLAYER_SPAWN_CHANGE ->
                    bed(kind, h.reinterpret(SsEvents.PlayerBlockEvent.SIZE));
            case SsEvents.event.PLAYER_CHANGE_WORLD -> changeWorld(h.reinterpret(SsEvents.PlayerWorldEvent.SIZE));
            case SsEvents.event.PLAYER_GAME_MODE_CHANGE -> gameMode(h.reinterpret(SsEvents.GameModeEvent.SIZE));
            case SsEvents.event.PLAYER_ADVANCEMENT_DONE -> advancement(h.reinterpret(SsEvents.AdvancementEvent.SIZE));
            case SsEvents.event.PLAYER_CUSTOM_CLICK -> customClick(h.reinterpret(SsEvents.CustomClickEvent.SIZE));
            case SsEvents.event.PLAYER_LAUNCH_PROJECTILE -> PaperEvents.aboutToLaunch(
                    player(h.reinterpret(SsEvents.LaunchProjectileEvent.SIZE), SsEvents.LaunchProjectileEvent.player));
            default -> null;
        };
    }

    private static Events.State toggle(int kind, MemorySegment e) {
        VPlayer p = player(e, SsEvents.PlayerToggleEvent.player);
        boolean on = e.get(JAVA_INT, SsEvents.PlayerToggleEvent.on) != 0;
        if (p == null) {
            return null;
        }
        Event event = switch (kind) {
            case SsEvents.event.PLAYER_TOGGLE_SNEAK -> Events.listens(PlayerToggleSneakEvent.class) ? new PlayerToggleSneakEvent(p, on) : null;
            case SsEvents.event.PLAYER_TOGGLE_SPRINT -> Events.listens(PlayerToggleSprintEvent.class) ? new PlayerToggleSprintEvent(p, on) : null;
            default -> Events.listens(PlayerToggleFlightEvent.class) ? new PlayerToggleFlightEvent(p, on) : null;
        };
        return EventStates.Fire.of(e, event);
    }

    private static Events.State held(MemorySegment e) {
        VPlayer p = player(e, SsEvents.ItemHeldEvent.player);
        if (p == null || !Events.listens(PlayerItemHeldEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerItemHeldEvent(p, e.get(JAVA_INT, SsEvents.ItemHeldEvent.previous),
                e.get(JAVA_INT, SsEvents.ItemHeldEvent.slot)));
    }

    static EquipmentSlot hand(int hand) {
        return hand == 1 ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
    }

    private static Events.State consume(MemorySegment e) {
        VPlayer p = player(e, SsEvents.PlayerItemEvent.player);
        if (p == null || !Events.listens(PlayerItemConsumeEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerItemConsumeEvent(p, WorldEvents.stack(e, SsEvents.PlayerItemEvent.item),
                hand(e.get(JAVA_INT, SsEvents.PlayerItemEvent.hand))));
    }

    private static Events.State kick(MemorySegment e) {
        VPlayer p = player(e, SsEvents.KickEvent.player);
        if (p == null || !Events.listens(PlayerKickEvent.class)) {
            return null;
        }
        Component reason = Events.fromJson(str(e, SsEvents.KickEvent.reason));
        PlayerKickEvent event = new PlayerKickEvent(p, reason, Component.translatable("multiplayer.player.left",
                net.kyori.adventure.text.format.NamedTextColor.YELLOW, p.displayName()), PlayerKickEvent.Cause.PLUGIN);
        return EventStates.Fire.of(e, event, () -> {
            if (!event.reason().equals(reason)) {
                Events.setText(e.get(ADDRESS, SsEvents.KickEvent.reason_out), Texts.json(event.reason()), SsCore.text_format.JSON);
            }
        });
    }

    private static Events.State statistic(MemorySegment e) {
        VPlayer p = player(e, SsEvents.StatisticEvent.player);
        if (p == null || !Events.listens(PlayerStatisticIncrementEvent.class)) {
            return null;
        }
        String name = str(e, SsEvents.StatisticEvent.statistic);
        if (highFrequency(name)) {
            return null;
        }
        VStatistics.Parsed stat = VStatistics.parse(name);
        if (stat == null) {
            return null;
        }
        int previous = e.get(JAVA_INT, SsEvents.StatisticEvent.previous);
        int value = e.get(JAVA_INT, SsEvents.StatisticEvent.value);
        PlayerStatisticIncrementEvent event = stat.material() != null
                ? new PlayerStatisticIncrementEvent(p, stat.statistic(), previous, value, stat.material())
                : stat.entity() != null
                        ? new PlayerStatisticIncrementEvent(p, stat.statistic(), previous, value, stat.entity())
                        : new PlayerStatisticIncrementEvent(p, stat.statistic(), previous, value);
        return EventStates.Fire.of(e, event);
    }

    /**
     * The statistics Paper fires no {@code PlayerStatisticIncrementEvent} for: the distances moved
     * and the times counted every tick.
     */
    private static boolean highFrequency(String name) {
        return name.endsWith("_one_cm") || name.endsWith(":minecraft.play_time") || name.endsWith(":minecraft.total_world_time")
                || name.endsWith(":minecraft.time_since_death") || name.endsWith(":minecraft.time_since_rest")
                || name.endsWith(":minecraft.sneak_time");
    }

    private static Events.State pack(MemorySegment e) {
        VPlayer p = player(e, SsEvents.ResourcePackEvent.player);
        if (p == null) {
            return null;
        }
        PlayerResourcePackStatusEvent.Status status = switch (e.get(JAVA_INT, SsEvents.ResourcePackEvent.status)) {
            case SsEvents.resource_pack_status.SUCCESSFULLY_LOADED -> PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED;
            case SsEvents.resource_pack_status.DECLINED -> PlayerResourcePackStatusEvent.Status.DECLINED;
            case SsEvents.resource_pack_status.FAILED_DOWNLOAD -> PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD;
            case SsEvents.resource_pack_status.ACCEPTED -> PlayerResourcePackStatusEvent.Status.ACCEPTED;
            case SsEvents.resource_pack_status.DOWNLOADED -> PlayerResourcePackStatusEvent.Status.DOWNLOADED;
            case SsEvents.resource_pack_status.INVALID_URL -> PlayerResourcePackStatusEvent.Status.INVALID_URL;
            case SsEvents.resource_pack_status.FAILED_RELOAD -> PlayerResourcePackStatusEvent.Status.FAILED_RELOAD;
            default -> PlayerResourcePackStatusEvent.Status.DISCARDED;
        };
        p.resourcePackStatus = status;
        if (!Events.listens(PlayerResourcePackStatusEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerResourcePackStatusEvent(p, uuid(e, SsEvents.ResourcePackEvent.pack), status));
    }

    private static Events.State swap(MemorySegment e) {
        VPlayer p = player(e, SsEvents.SwapHandsEvent.player);
        if (p == null || !Events.listens(PlayerSwapHandItemsEvent.class)) {
            return null;
        }
        // The event carries the items each hand gets.
        return EventStates.Fire.of(e, new PlayerSwapHandItemsEvent(p, WorldEvents.stack(e, SsEvents.SwapHandsEvent.off_hand),
                WorldEvents.stack(e, SsEvents.SwapHandsEvent.main_hand)));
    }

    private static Events.State exp(MemorySegment e) {
        VPlayer p = player(e, SsEvents.ExpChangeEvent.player);
        if (p == null || !Events.listens(PlayerExpChangeEvent.class)) {
            return null;
        }
        Entity orb = WorldEvents.entity((VWorld) p.getWorld(), uuid(e, SsEvents.ExpChangeEvent.orb), null);
        PlayerExpChangeEvent event = new PlayerExpChangeEvent(p, orb, e.get(JAVA_INT, SsEvents.ExpChangeEvent.amount));
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.ExpChangeEvent.amount, event.getAmount()));
    }

    private static Events.State attack(MemorySegment e) {
        VPlayer p = player(e, SsEvents.InteractEntityEvent.player);
        if (p == null || !Events.listens(PrePlayerAttackEntityEvent.class)) {
            return null;
        }
        Entity target = WorldEvents.entity((VWorld) p.getWorld(), uuid(e, SsEvents.InteractEntityEvent.entity), null);
        return target == null ? null : EventStates.Fire.of(e, new PrePlayerAttackEntityEvent(p, target, true));
    }

    private static Events.State bed(int kind, MemorySegment e) {
        VPlayer p = player(e, SsEvents.PlayerBlockEvent.player);
        VWorld w = world(e, SsEvents.PlayerBlockEvent.world);
        if (p == null || w == null) {
            return null;
        }
        Block bed = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.PlayerBlockEvent.pos));
        Event event = switch (kind) {
            case SsEvents.event.PLAYER_BED_ENTER -> Events.listens(PlayerBedEnterEvent.class)
                    ? new PlayerBedEnterEvent(p, bed, PlayerBedEnterEvent.BedEnterResult.OK, new BedAction()) : null;
            case SsEvents.event.PLAYER_BED_LEAVE -> Events.listens(PlayerBedLeaveEvent.class) ? new PlayerBedLeaveEvent(p, bed, true) : null;
            default -> Events.listens(PlayerSpawnChangeEvent.class) ? new PlayerSpawnChangeEvent(p, bed.getLocation(), false,
                    bed.getType() == org.bukkit.Material.RESPAWN_ANCHOR ? PlayerSpawnChangeEvent.Cause.RESPAWN_ANCHOR
                            : PlayerSpawnChangeEvent.Cause.BED) : null;
        };
        return EventStates.Fire.of(e, event);
    }

    private static Events.State changeWorld(MemorySegment e) {
        VPlayer p = player(e, SsEvents.PlayerWorldEvent.player);
        VWorld from = world(e, SsEvents.PlayerWorldEvent.from);
        if (p == null || from == null || !Events.listens(PlayerChangedWorldEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerChangedWorldEvent(p, from));
    }

    static GameMode gameMode(int id) {
        return switch (id) {
            case 1 -> GameMode.CREATIVE;
            case 2 -> GameMode.ADVENTURE;
            case 3 -> GameMode.SPECTATOR;
            default -> GameMode.SURVIVAL;
        };
    }

    /** Set while {@code Player.setGameMode} runs: its change event has the cause PLUGIN. */
    static final ThreadLocal<Boolean> GAME_MODE_BY_PLUGIN = new ThreadLocal<>();

    private static Events.State gameMode(MemorySegment e) {
        VPlayer p = player(e, SsEvents.GameModeEvent.player);
        if (p == null || !Events.listens(PlayerGameModeChangeEvent.class)) {
            return null;
        }
        // Changes the server makes itself come from commands (the native event has no cause).
        var cause = Boolean.TRUE.equals(GAME_MODE_BY_PLUGIN.get()) ? PlayerGameModeChangeEvent.Cause.PLUGIN
                : PlayerGameModeChangeEvent.Cause.COMMAND;
        return EventStates.Fire.of(e, new PlayerGameModeChangeEvent(p, gameMode(e.get(JAVA_INT, SsEvents.GameModeEvent.to)),
                cause, null));
    }

    private static Events.State advancement(MemorySegment e) {
        VPlayer p = player(e, SsEvents.AdvancementEvent.player);
        NamespacedKey key = NamespacedKey.fromString(str(e, SsEvents.AdvancementEvent.advancement));
        if (p == null || key == null || !Events.listens(PlayerAdvancementDoneEvent.class) || !VAdvancements.available()) {
            return null;
        }
        var a = VAdvancements.get(key);
        if (a == null) {
            return null;
        }
        if (!NativeProps.hasEvents18()) {
            return EventStates.Fire.of(e, new PlayerAdvancementDoneEvent(p, a));
        }
        // The chat announcement (none when the advancement does not announce): plugins may change or remove it.
        String json = str(e, SsEvents.AdvancementEvent.message);
        Component message = json.isEmpty() ? null : Events.fromJson(json);
        var event = new PlayerAdvancementDoneEvent(p, a, message);
        return EventStates.Fire.of(e, event, () -> {
            Component now = event.message();
            if (!java.util.Objects.equals(now, message)) {
                Events.setText(e.get(java.lang.foreign.ValueLayout.ADDRESS, SsEvents.AdvancementEvent.message_out),
                        now == null ? "" : Texts.json(now), SsCore.text_format.JSON);
            }
        });
    }

    /** A dialog's custom action: a callback of the layer's, or {@code PlayerCustomClickEvent}. */
    private static Events.State customClick(MemorySegment e) {
        VPlayer p = player(e, SsEvents.CustomClickEvent.player);
        String id = str(e, SsEvents.CustomClickEvent.id);
        String payload = str(e, SsEvents.CustomClickEvent.payload);
        if (p == null || VDialogs.runCallback(id, payload, p) || !Events.listens(io.papermc.paper.event.player.PlayerCustomClickEvent.class)) {
            return null;
        }
        net.kyori.adventure.key.Key key = net.kyori.adventure.key.Key.key(id);
        return EventStates.Fire.of(e, new CustomClick(key, VGameConnection.of(p), payload));
    }

    /** Paper's custom click event with the action's payload. */
    static final class CustomClick extends io.papermc.paper.event.player.PlayerCustomClickEvent {
        private final String payload;

        CustomClick(net.kyori.adventure.key.Key id, io.papermc.paper.connection.PlayerCommonConnection connection, String payload) {
            super(id, connection);
            this.payload = payload;
        }

        @Override
        public net.kyori.adventure.nbt.api.BinaryTagHolder getTag() {
            return payload.isEmpty() ? null : net.kyori.adventure.nbt.api.BinaryTagHolder.binaryTagHolder(payload);
        }

        @Override
        public io.papermc.paper.dialog.DialogResponseView getDialogResponseView() {
            return payload.isEmpty() ? null : new VDialogs.Response(payload);
        }
    }

    /** The action of a player who falls asleep: the server fires the event only when sleeping is allowed. */
    record BedAction() implements io.papermc.paper.block.bed.BedEnterAction {
        @Override
        public io.papermc.paper.block.bed.BedRuleResult canSleep() {
            return io.papermc.paper.block.bed.BedRuleResult.ALLOWED;
        }

        @Override
        public io.papermc.paper.block.bed.BedRuleResult canSetSpawn() {
            return io.papermc.paper.block.bed.BedRuleResult.ALLOWED;
        }

        @Override
        public io.papermc.paper.block.bed.BedEnterProblem problem() {
            return null;
        }

        @Override
        public Component errorMessage() {
            return null;
        }
    }
}
