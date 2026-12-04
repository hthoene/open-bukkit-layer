// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import io.papermc.paper.event.player.PlayerPurchaseEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Entity;
import org.bukkit.event.Event;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.entity.VillagerReplenishTradeEvent;
import org.bukkit.event.inventory.TradeSelectEvent;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;

import static dev.soulshale.bukkit.Events.str;
import static dev.soulshale.bukkit.Events.uuid;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/**
 * Native trade events → Bukkit events: a player selecting and making trades, merchants getting
 * and restocking trades. Trades travel as Vanilla's offer SNBT.
 */
final class TradeEvents {
    private TradeEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(TradeSelectEvent.class, SsEvents.event.TRADE_SELECT);
        m.put(PlayerTradeEvent.class, SsEvents.event.PLAYER_TRADE);
        m.put(PlayerPurchaseEvent.class, SsEvents.event.PLAYER_TRADE);
        m.put(VillagerAcquireTradeEvent.class, SsEvents.event.VILLAGER_ACQUIRE_TRADE);
        m.put(VillagerReplenishTradeEvent.class, SsEvents.event.VILLAGER_REPLENISH_TRADE);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.TRADE_SELECT -> select(h.reinterpret(SsEvents.TradeSelectEvent.SIZE));
            case SsEvents.event.PLAYER_TRADE -> trade(h.reinterpret(SsEvents.PlayerTradeEvent.SIZE));
            case SsEvents.event.VILLAGER_ACQUIRE_TRADE, SsEvents.event.VILLAGER_REPLENISH_TRADE ->
                    merchant(kind, h.reinterpret(SsEvents.TradeEvent.SIZE));
            default -> null;
        };
    }

    /** A trade of Vanilla's offer SNBT. */
    static MerchantRecipe recipe(String snbt) {
        return VEntityMobsMore.recipe(Snbt.compound(snbt));
    }

    /** Vanilla's offer SNBT of a trade; empty for one without an ingredient. */
    static String snbt(MerchantRecipe recipe) {
        try {
            return Snbt.write(VEntityMobsMore.offerNbt(recipe));
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    /** The player's merchant view, naming the merchant of the event (a villager, else the one it had). */
    private static VMenuViews.Merchants view(VPlayer p, Entity merchant) {
        if (!(MenuEvents.view(p, "minecraft:merchant") instanceof VMenuViews.Merchants view)) {
            return null;
        }
        if (merchant instanceof Merchant m) {
            view.merchant = m;
        }
        return view;
    }

    private static Entity entity(VPlayer p, MemorySegment e, long offset) {
        return p.getWorld() instanceof VWorld w ? WorldEvents.entity(w, uuid(e, offset), null) : null;
    }

    private static Events.State select(MemorySegment e) {
        VPlayer p = Layer.server.players.get(uuid(e, SsEvents.TradeSelectEvent.player));
        if (p == null || !Events.listens(TradeSelectEvent.class)) {
            return null;
        }
        VMenuViews.Merchants view = view(p, entity(p, e, SsEvents.TradeSelectEvent.merchant));
        return view == null ? null : EventStates.Fire.of(e, new TradeSelectEvent(view, e.get(JAVA_INT, SsEvents.TradeSelectEvent.index)));
    }

    /**
     * Paper's {@code PlayerTradeEvent} with a villager or wandering trader, its parent {@code
     * PlayerPurchaseEvent} with another merchant. Whether it rewards experience and counts as a
     * use can be changed; another trade cannot be put in its place.
     */
    private static Events.State trade(MemorySegment e) {
        VPlayer p = Layer.server.players.get(uuid(e, SsEvents.PlayerTradeEvent.player));
        if (p == null || !Events.listens(PlayerPurchaseEvent.class)) {
            return null;
        }
        Entity who = entity(p, e, SsEvents.PlayerTradeEvent.merchant);
        Merchant merchant = who instanceof Merchant m ? m : view(p, null) instanceof VMenuViews.Merchants v ? v.merchant : null;
        if (merchant == null) {
            return null;
        }
        MerchantRecipe recipe = recipe(str(e, SsEvents.PlayerTradeEvent.trade));
        boolean exp = e.get(JAVA_INT, SsEvents.PlayerTradeEvent.reward_exp) != 0;
        boolean uses = e.get(JAVA_INT, SsEvents.PlayerTradeEvent.increase_uses) != 0;
        PlayerPurchaseEvent event = merchant instanceof AbstractVillager villager
                ? new PlayerTradeEvent(p, villager, recipe, exp, uses) : new PlayerPurchaseEvent(p, merchant, recipe, exp, uses);
        return EventStates.Fire.of(e, event, () -> {
            e.set(JAVA_INT, SsEvents.PlayerTradeEvent.reward_exp, event.isRewardingExp() ? 1 : 0);
            e.set(JAVA_INT, SsEvents.PlayerTradeEvent.increase_uses, event.willIncreaseTradeUses() ? 1 : 0);
        });
    }

    /** A new or restocked trade; a trade set in its place (or changed) goes back as offer SNBT. */
    private static Events.State merchant(int kind, MemorySegment e) {
        boolean acquire = kind == SsEvents.event.VILLAGER_ACQUIRE_TRADE;
        if (!Events.listens(acquire ? VillagerAcquireTradeEvent.class : VillagerReplenishTradeEvent.class)) {
            return null;
        }
        VWorld w = WorldEvents.contextWorld();
        if (!(WorldEvents.entity(w, uuid(e, SsEvents.TradeEvent.merchant), WorldEvents.key(e, SsEvents.TradeEvent.kind))
                instanceof AbstractVillager villager)) {
            return null;
        }
        String original = str(e, SsEvents.TradeEvent.trade);
        MerchantRecipe recipe = recipe(original);
        String[] written = {snbt(recipe)};
        MemorySegment out = e.get(ADDRESS, SsEvents.TradeEvent.trade_out);
        if (acquire) {
            VillagerAcquireTradeEvent event = new VillagerAcquireTradeEvent(villager, recipe);
            return EventStates.Fire.of(e, event, () -> writeBack(event.getRecipe(), written, out));
        }
        VillagerReplenishTradeEvent event = new VillagerReplenishTradeEvent(villager, recipe);
        return EventStates.Fire.of(e, event, () -> writeBack(event.getRecipe(), written, out));
    }

    private static void writeBack(MerchantRecipe now, String[] written, MemorySegment out) {
        if (now == null) {
            return;
        }
        String snbt = snbt(now);
        if (!snbt.isEmpty() && !snbt.equals(written[0])) {
            written[0] = snbt;
            Events.setText(out, snbt, SsCore.text_format.PLAIN);
        }
    }
}
