// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.google.gson.JsonArray;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEvents;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.sign.Side;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import static dev.soulshale.bukkit.Events.uuid;
import static dev.soulshale.bukkit.Events.world;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Native block events → Bukkit events: growing, forming, spreading, fading, leaves decaying,
 * bone meal, trees and huge mushrooms growing, sign texts and dispensers.
 */
final class BlockEvents {
    private BlockEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(BlockGrowEvent.class, SsEvents.event.BLOCK_GROW);
        m.put(BlockFormEvent.class, SsEvents.event.BLOCK_FORM);
        m.put(BlockSpreadEvent.class, SsEvents.event.BLOCK_SPREAD);
        m.put(BlockFadeEvent.class, SsEvents.event.BLOCK_FADE);
        m.put(LeavesDecayEvent.class, SsEvents.event.LEAVES_DECAY);
        m.put(BlockFertilizeEvent.class, SsEvents.event.BLOCK_FERTILIZE);
        m.put(StructureGrowEvent.class, SsEvents.event.STRUCTURE_GROW);
        m.put(SignChangeEvent.class, SsEvents.event.SIGN_CHANGE);
        m.put(BlockDispenseEvent.class, SsEvents.event.BLOCK_DISPENSE);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.BLOCK_GROW, SsEvents.event.BLOCK_FORM, SsEvents.event.BLOCK_SPREAD, SsEvents.event.BLOCK_FADE,
                    SsEvents.event.LEAVES_DECAY -> change(kind, h.reinterpret(SsEvents.BlockChangeEvent.SIZE));
            case SsEvents.event.BLOCK_FERTILIZE -> fertilize(h.reinterpret(SsEvents.PlayerBlockEvent.SIZE));
            case SsEvents.event.STRUCTURE_GROW -> structure(h.reinterpret(SsEvents.StructureGrowEvent.SIZE));
            case SsEvents.event.SIGN_CHANGE -> sign(h.reinterpret(SsEvents.SignChangeEvent.SIZE));
            case SsEvents.event.BLOCK_DISPENSE -> dispense(h.reinterpret(SsEvents.DispenseEvent.SIZE));
            case SsEvents.event.BLOCK_DROP -> PaperEvents.blockDrop(h.reinterpret(SsEvents.BlockDropEvent.SIZE));
            default -> null;
        };
    }

    private static Events.State change(int kind, MemorySegment e) {
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.BLOCK_GROW -> BlockGrowEvent.class;
            case SsEvents.event.BLOCK_FORM -> BlockFormEvent.class;
            case SsEvents.event.BLOCK_SPREAD -> BlockSpreadEvent.class;
            case SsEvents.event.BLOCK_FADE -> BlockFadeEvent.class;
            default -> LeavesDecayEvent.class;
        };
        VWorld w = world(e, SsEvents.BlockChangeEvent.world);
        if (w == null || !Events.listens(type)) {
            return null;
        }
        int[] p = WorldEvents.pos(e, SsEvents.BlockChangeEvent.pos);
        Block block = WorldEvents.block(w, p);
        BlockState next = VBlockState.create(w, p[0], p[1], p[2], e.get(JAVA_INT, SsEvents.BlockChangeEvent.new_state));
        Event event = switch (kind) {
            case SsEvents.event.BLOCK_GROW -> new BlockGrowEvent(block, next);
            case SsEvents.event.BLOCK_FORM -> new BlockFormEvent(block, next);
            // The record has no source block: the block itself stands for it.
            case SsEvents.event.BLOCK_SPREAD -> new BlockSpreadEvent(block, block, next);
            case SsEvents.event.BLOCK_FADE -> new BlockFadeEvent(block, next);
            default -> new LeavesDecayEvent(block);
        };
        return EventStates.Fire.of(e, event);
    }

    private static Events.State fertilize(MemorySegment e) {
        VWorld w = world(e, SsEvents.PlayerBlockEvent.world);
        if (w == null || !Events.listens(BlockFertilizeEvent.class)) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.PlayerBlockEvent.player));
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.PlayerBlockEvent.pos));
        // The changed blocks are not known before the bone meal applies: the list is empty.
        return EventStates.Fire.of(e, new BlockFertilizeEvent(block, player, new ArrayList<>()));
    }

    /** The tree or huge mushroom a sapling, propagule, fungus or mushroom grows into. */
    static TreeType tree(Material m) {
        return switch (m) {
            case SPRUCE_SAPLING -> TreeType.REDWOOD;
            case BIRCH_SAPLING -> TreeType.BIRCH;
            case JUNGLE_SAPLING -> TreeType.SMALL_JUNGLE;
            case ACACIA_SAPLING -> TreeType.ACACIA;
            case DARK_OAK_SAPLING -> TreeType.DARK_OAK;
            case CHERRY_SAPLING -> TreeType.CHERRY;
            case PALE_OAK_SAPLING -> TreeType.PALE_OAK;
            case MANGROVE_PROPAGULE -> TreeType.MANGROVE;
            case AZALEA, FLOWERING_AZALEA -> TreeType.AZALEA;
            case RED_MUSHROOM -> TreeType.RED_MUSHROOM;
            case BROWN_MUSHROOM -> TreeType.BROWN_MUSHROOM;
            case CRIMSON_FUNGUS -> TreeType.CRIMSON_FUNGUS;
            case WARPED_FUNGUS -> TreeType.WARPED_FUNGUS;
            default -> TreeType.TREE;
        };
    }

    private static Events.State structure(MemorySegment e) {
        VWorld w = world(e, SsEvents.StructureGrowEvent.world);
        if (w == null || !Events.listens(StructureGrowEvent.class)) {
            return null;
        }
        int[] p = WorldEvents.pos(e, SsEvents.StructureGrowEvent.pos);
        Material from = Materials.of(e.get(JAVA_INT, SsEvents.StructureGrowEvent.state));
        Player player = Layer.server.players.get(uuid(e, SsEvents.StructureGrowEvent.player));
        // The blocks of the tree are not known before it grows: the list is empty.
        return EventStates.Fire.of(e, new StructureGrowEvent(new org.bukkit.Location(w, p[0], p[1], p[2]), tree(from),
                player != null, player, new ArrayList<>()));
    }

    private static Events.State sign(MemorySegment e) {
        VWorld w = world(e, SsEvents.SignChangeEvent.world);
        Player player = Layer.server.players.get(uuid(e, SsEvents.SignChangeEvent.player));
        if (w == null || player == null || !Events.listens(SignChangeEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.SignChangeEvent.pos));
        List<Component> lines = new ArrayList<>();
        int n = WorldEvents.count(e, SsEvents.SignChangeEvent.lines);
        MemorySegment data = WorldEvents.items(e, SsEvents.SignChangeEvent.lines, SsCore.Str.SIZE);
        for (int i = 0; i < n; i++) {
            lines.add(Component.text(dev.soulshale.jvm.Native.string(data.asSlice(i * SsCore.Str.SIZE, SsCore.Str.SIZE))));
        }
        while (lines.size() < 4) {
            lines.add(Component.empty());
        }
        List<Component> before = List.copyOf(lines);
        Side side = e.get(JAVA_INT, SsEvents.SignChangeEvent.front) != 0 ? Side.FRONT : Side.BACK;
        SignChangeEvent event = new SignChangeEvent(block, player, lines, side);
        return EventStates.Fire.of(e, event, () -> {
            if (!event.lines().equals(before)) {
                JsonArray out = new JsonArray();
                for (Component c : event.lines()) {
                    out.add(net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson()
                            .serializeToTree(c == null ? Component.empty() : c));
                }
                Events.setText(e.get(ADDRESS, SsEvents.SignChangeEvent.lines_out), out.toString(), SsCore.text_format.JSON);
            }
        });
    }

    private static Events.State dispense(MemorySegment e) {
        VWorld w = world(e, SsEvents.DispenseEvent.world);
        if (w == null || !Events.listens(BlockDispenseEvent.class)) {
            return null;
        }
        Block block = WorldEvents.block(w, WorldEvents.pos(e, SsEvents.DispenseEvent.pos));
        ItemStack item = WorldEvents.stack(e, SsEvents.DispenseEvent.item);
        ItemStack[] written = {item.clone()};
        BlockDispenseEvent event = new BlockDispenseEvent(block, item, new Vector());
        return EventStates.Fire.of(e, event, () -> {
            if (!event.getItem().equals(written[0])) {
                written[0] = event.getItem().clone();
                e.set(JAVA_LONG, SsEvents.DispenseEvent.item, Api.stack(VItemStack.snbt(written[0])));
            }
        });
    }
}
