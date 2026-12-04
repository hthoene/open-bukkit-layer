// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import dev.soulshale.jvm.abi.SsEvents;
import io.papermc.paper.event.block.BlockBreakBlockEvent;
import io.papermc.paper.event.block.BlockBreakProgressUpdateEvent;
import io.papermc.paper.event.block.BlockPreDispenseEvent;
import io.papermc.paper.event.block.CompostItemEvent;
import io.papermc.paper.event.block.PlayerShearBlockEvent;
import io.papermc.paper.event.block.TargetHitEvent;
import java.lang.foreign.MemorySegment;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import static dev.soulshale.bukkit.Events.uuid;
import static dev.soulshale.bukkit.WorldEvents.block;
import static dev.soulshale.bukkit.WorldEvents.pos;
import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;

/** The rest of {@link BlockSystemEvents}: blocks broken by blocks, digging progress, dispensers, shears, targets, composters. */
final class BlockSystemEventsMore {
    private BlockSystemEventsMore() {}

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.BLOCK_BREAK_BLOCK -> breakBlock(h.reinterpret(SsEvents.BlockBreakBlockEvent.SIZE));
            case SsEvents.event.BLOCK_BREAK_PROGRESS -> progress(h.reinterpret(SsEvents.BreakProgressEvent.SIZE));
            case SsEvents.event.BLOCK_PRE_DISPENSE -> preDispense(h.reinterpret(SsEvents.PreDispenseEvent.SIZE));
            case SsEvents.event.PLAYER_SHEAR_BLOCK -> shear(h.reinterpret(SsEvents.ShearBlockEvent.SIZE));
            case SsEvents.event.TARGET_HIT -> target(h.reinterpret(SsEvents.TargetHitEvent.SIZE));
            case SsEvents.event.BLOCK_DESTROY -> destroy(h.reinterpret(SsEvents.BlockDestroyEvent.SIZE));
            case SsEvents.event.COMPOST_ITEM -> compost(h.reinterpret(SsEvents.CompostEvent.SIZE));
            default -> WorldSystemEvents.create(kind, h);
        };
    }

    private static Events.State breakBlock(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.BlockBreakBlockEvent.world);
        if (w == null || !Events.listens(BlockBreakBlockEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.BlockBreakBlockEvent.pos));
        Block source = block(w, pos(e, SsEvents.BlockBreakBlockEvent.source));
        List<ItemStack> drops = WorldEvents.stacks(e, SsEvents.BlockBreakBlockEvent.drops);
        List<ItemStack> before = BlockSystemEvents.copy(drops);
        var event = new BlockBreakBlockEvent(block, source, drops);
        return EventStates.Fire.of(e, event, () -> {
            if (!event.getDrops().equals(before)) {
                WorldEvents.setStacks(e.get(ADDRESS, SsEvents.BlockBreakBlockEvent.drops_out), event.getDrops());
            }
        });
    }

    private static Events.State progress(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.BreakProgressEvent.world);
        if (w == null || !Events.listens(BlockBreakProgressUpdateEvent.class)) {
            return null;
        }
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.BreakProgressEvent.entity), null);
        if (entity == null) {
            return null;
        }
        return EventStates.Fire.of(e, new BlockBreakProgressUpdateEvent(block(w, pos(e, SsEvents.BreakProgressEvent.pos)),
                e.get(JAVA_FLOAT, SsEvents.BreakProgressEvent.progress), entity));
    }

    private static Events.State preDispense(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.PreDispenseEvent.world);
        if (w == null || !Events.listens(BlockPreDispenseEvent.class)) {
            return null;
        }
        return EventStates.Fire.of(e, new BlockPreDispenseEvent(block(w, pos(e, SsEvents.PreDispenseEvent.pos)),
                WorldEvents.stack(e, SsEvents.PreDispenseEvent.item), e.get(JAVA_INT, SsEvents.PreDispenseEvent.slot)));
    }

    private static Events.State shear(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.ShearBlockEvent.world);
        Player player = Layer.server.players.get(uuid(e, SsEvents.ShearBlockEvent.player));
        if (w == null || player == null || !Events.listens(PlayerShearBlockEvent.class)) {
            return null;
        }
        List<ItemStack> drops = WorldEvents.stacks(e, SsEvents.ShearBlockEvent.drops);
        List<ItemStack> before = BlockSystemEvents.copy(drops);
        EquipmentSlot hand = e.get(JAVA_INT, SsEvents.ShearBlockEvent.hand) == 0 ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        var event = new PlayerShearBlockEvent(player, block(w, pos(e, SsEvents.ShearBlockEvent.pos)),
                WorldEvents.stack(e, SsEvents.ShearBlockEvent.item), hand, drops);
        return EventStates.Fire.of(e, event, () -> {
            if (!event.getDrops().equals(before)) {
                WorldEvents.setStacks(e.get(ADDRESS, SsEvents.ShearBlockEvent.drops_out), event.getDrops());
            }
        });
    }

    private static Events.State target(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.TargetHitEvent.world);
        if (w == null || !Events.listens(TargetHitEvent.class)) {
            return null;
        }
        if (!(WorldEvents.entity(w, uuid(e, SsEvents.TargetHitEvent.projectile), null) instanceof Projectile projectile)) {
            return null;
        }
        var event = new TargetHitEvent(projectile, block(w, pos(e, SsEvents.TargetHitEvent.pos)),
                WorldEvents.face(e.get(JAVA_INT, SsEvents.TargetHitEvent.face)), e.get(JAVA_INT, SsEvents.TargetHitEvent.signal));
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_INT, SsEvents.TargetHitEvent.signal, event.getSignalStrength()));
    }

    private static Events.State destroy(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.BlockDestroyEvent.world);
        if (w == null || !Events.listens(BlockDestroyEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.BlockDestroyEvent.pos));
        var event = new BlockDestroyEvent(block, VBlockData.of(e.get(JAVA_INT, SsEvents.BlockDestroyEvent.new_state)),
                VBlockData.of(e.get(JAVA_INT, SsEvents.BlockDestroyEvent.old_state)), 0,
                e.get(JAVA_INT, SsEvents.BlockDestroyEvent.drops) != 0);
        event.setPlayEffect(e.get(JAVA_INT, SsEvents.BlockDestroyEvent.effect) != 0);
        return EventStates.Fire.of(e, event, () -> {
            e.set(JAVA_INT, SsEvents.BlockDestroyEvent.drops, event.willDrop() ? 1 : 0);
            e.set(JAVA_INT, SsEvents.BlockDestroyEvent.effect, event.playEffect() ? 1 : 0);
        });
    }

    private static Events.State compost(MemorySegment e) {
        VWorld w = BlockSystemEvents.w(e, SsEvents.CompostEvent.world);
        if (w == null || !Events.listens(CompostItemEvent.class)) {
            return null;
        }
        var event = new CompostItemEvent(block(w, pos(e, SsEvents.CompostEvent.pos)),
                WorldEvents.stack(e, SsEvents.CompostEvent.item), e.get(JAVA_INT, SsEvents.CompostEvent.raise) != 0 ? 1 : 0);
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_INT, SsEvents.CompostEvent.raise, event.getLevelsToRaise() > 0 ? 1 : 0));
    }
}
