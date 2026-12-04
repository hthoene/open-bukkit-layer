// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.event.player.PlayerAdvancementCriterionGrantEvent;
import com.destroystokyo.paper.event.player.PlayerRecipeBookClickEvent;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.block.Block;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerEggThrowEvent;
import org.bukkit.event.player.PlayerLocaleChangeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import static dev.soulshale.bukkit.Events.uuid;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Native player actions and block reactions → Bukkit events: buckets, the client's language,
 * thrown eggs, recipe book clicks, advancement criteria and game events reaching sculk blocks.
 */
final class PlayerActionEvents {
    private PlayerActionEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(PlayerBucketEmptyEvent.class, SsEvents.event.PLAYER_BUCKET);
        m.put(PlayerBucketFillEvent.class, SsEvents.event.PLAYER_BUCKET);
        m.put(PlayerLocaleChangeEvent.class, SsEvents.event.PLAYER_LOCALE_CHANGE);
        m.put(PlayerEggThrowEvent.class, SsEvents.event.PLAYER_EGG_THROW);
        m.put(PlayerRecipeBookClickEvent.class, SsEvents.event.PLAYER_RECIPE_BOOK_CLICK);
        m.put(PlayerAdvancementCriterionGrantEvent.class, SsEvents.event.PLAYER_ADVANCEMENT_CRITERION);
        m.put(BlockReceiveGameEvent.class, SsEvents.event.BLOCK_RECEIVE_GAME_EVENT);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.PLAYER_BUCKET -> bucket(h.reinterpret(SsEvents.BucketEvent.SIZE));
            case SsEvents.event.PLAYER_LOCALE_CHANGE -> locale(h.reinterpret(SsEvents.LocaleChangeEvent.SIZE));
            case SsEvents.event.PLAYER_EGG_THROW -> egg(h.reinterpret(SsEvents.EggThrowEvent.SIZE));
            case SsEvents.event.PLAYER_RECIPE_BOOK_CLICK -> recipe(h.reinterpret(SsEvents.RecipeBookClickEvent.SIZE));
            case SsEvents.event.PLAYER_ADVANCEMENT_CRITERION -> criterion(h.reinterpret(SsEvents.AdvancementCriterionEvent.SIZE));
            case SsEvents.event.BLOCK_RECEIVE_GAME_EVENT -> gameEvent(h.reinterpret(SsEvents.BlockGameEvent.SIZE));
            default -> null;
        };
    }

    private static VPlayer player(MemorySegment e, long offset) {
        return Layer.server.players.get(uuid(e, offset));
    }

    private static Events.State bucket(MemorySegment e) {
        boolean empty = e.get(JAVA_INT, SsEvents.BucketEvent.action) == SsEvents.bucket_action.EMPTY;
        VWorld w = Events.world(e, SsEvents.BucketEvent.world);
        VPlayer p = player(e, SsEvents.BucketEvent.player);
        if (w == null || p == null || !Events.listens(empty ? PlayerBucketEmptyEvent.class : PlayerBucketFillEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.BucketEvent.pos));
        Block clicked = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.BucketEvent.clicked));
        ItemStack bucket = WorldEvents.stack(e, SsEvents.BucketEvent.bucket);
        ItemStack result = WorldEvents.stack(e, SsEvents.BucketEvent.result);
        EquipmentSlot hand = e.get(JAVA_INT, SsEvents.BucketEvent.hand) == SsCore.hand.OFF ? EquipmentSlot.OFF_HAND
                : EquipmentSlot.HAND;
        var face = WorldEvents.face(e.get(JAVA_INT, SsEvents.BucketEvent.face));
        PlayerBucketEvent event = empty
                ? new PlayerBucketEmptyEvent(p, block, clicked, face, bucket.getType(), result, hand)
                : new PlayerBucketFillEvent(p, block, clicked, face, bucket.getType(), result, hand);
        ItemStack[] written = {result.clone()};
        return EventStates.Fire.of(e, event, () -> {
            ItemStack now = event.getItemStack();
            if (now != null && !now.equals(written[0])) {
                written[0] = now.clone();
                e.set(JAVA_LONG, SsEvents.BucketEvent.result, now.isEmpty() ? SsCore.item_stack.EMPTY : Api.stack(VItemStack.snbt(now)));
            }
        });
    }

    private static Events.State locale(MemorySegment e) {
        VPlayer p = player(e, SsEvents.LocaleChangeEvent.player);
        if (p == null || !Events.listens(PlayerLocaleChangeEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerLocaleChangeEvent(p, Events.str(e, SsEvents.LocaleChangeEvent.locale)));
    }

    private static Events.State egg(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.EggThrowEvent.world);
        VPlayer p = player(e, SsEvents.EggThrowEvent.player);
        if (w == null || p == null || !Events.listens(PlayerEggThrowEvent.class)
                || !(WorldEvents.entity(w, uuid(e, SsEvents.EggThrowEvent.egg), "minecraft:egg") instanceof Egg egg)) {
            return null;
        }
        EntityType type = VEntity.typeOf(WorldEvents.key(e, SsEvents.EggThrowEvent.hatch_type));
        int hatches = e.get(JAVA_INT, SsEvents.EggThrowEvent.hatches);
        var event = new PlayerEggThrowEvent(p, egg, e.get(JAVA_INT, SsEvents.EggThrowEvent.hatching) != 0,
                (byte) Math.min(hatches, Byte.MAX_VALUE), type == null ? EntityType.CHICKEN : type);
        return EventStates.Fire.of(e, event, () -> {
            e.set(JAVA_INT, SsEvents.EggThrowEvent.hatching, event.isHatching() ? 1 : 0);
            e.set(JAVA_INT, SsEvents.EggThrowEvent.hatches, Math.max(0, event.getNumHatches()));
            e.set(JAVA_INT, SsEvents.EggThrowEvent.hatch_type, Api.key(event.getHatchingType().getKey().toString()));
        });
    }

    private static Events.State recipe(MemorySegment e) {
        VPlayer p = player(e, SsEvents.RecipeBookClickEvent.player);
        NamespacedKey key = NamespacedKey.fromString(Events.str(e, SsEvents.RecipeBookClickEvent.recipe));
        if (p == null || key == null || !Events.listens(PlayerRecipeBookClickEvent.class)) {
            return null;
        }
        var event = new PlayerRecipeBookClickEvent(p, key, e.get(JAVA_INT, SsEvents.RecipeBookClickEvent.make_all) != 0);
        // the recipe a plugin sets instead is not taken (the record has no room for it)
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_INT, SsEvents.RecipeBookClickEvent.make_all, event.isMakeAll() ? 1 : 0));
    }

    private static Events.State criterion(MemorySegment e) {
        VPlayer p = player(e, SsEvents.AdvancementCriterionEvent.player);
        NamespacedKey key = NamespacedKey.fromString(Events.str(e, SsEvents.AdvancementCriterionEvent.advancement));
        if (p == null || key == null || !Events.listens(PlayerAdvancementCriterionGrantEvent.class)) {
            return null;
        }
        var advancement = Layer.server.getAdvancement(key);
        if (advancement == null) {
            return null;
        }
        return EventStates.Fire.of(e, new PlayerAdvancementCriterionGrantEvent(p, advancement,
                Events.str(e, SsEvents.AdvancementCriterionEvent.criterion)));
    }

    private static Events.State gameEvent(MemorySegment e) {
        VWorld w = Events.world(e, SsEvents.BlockGameEvent.world);
        if (w == null || !Events.listens(BlockReceiveGameEvent.class)) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(WorldEvents.key(e, SsEvents.BlockGameEvent.event));
        GameEvent event = key == null ? null : Registry.GAME_EVENT.get(key);
        if (event == null) {
            return null;
        }
        UUID id = uuid(e, SsEvents.BlockGameEvent.source);
        VPlayer p = Layer.server.players.get(id);
        Entity source = p != null ? p : id.equals(WorldEvents.NIL) ? null : WorldEvents.entity(w, id, null);
        return EventStates.Fire.of(e,
                new BlockReceiveGameEvent(event, WorldEvents.block(w, WorldEvents.pos(e, SsEvents.BlockGameEvent.pos)), source));
    }
}
