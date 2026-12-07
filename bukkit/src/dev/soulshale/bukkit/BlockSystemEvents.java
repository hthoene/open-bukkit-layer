// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import com.destroystokyo.paper.event.block.BeaconEffectEvent;
import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import dev.soulshale.jvm.abi.SsEvents;
import io.papermc.paper.event.block.BeaconActivatedEvent;
import io.papermc.paper.event.block.BeaconDeactivatedEvent;
import io.papermc.paper.event.block.BellRevealRaiderEvent;
import io.papermc.paper.event.block.BlockBreakBlockEvent;
import io.papermc.paper.event.block.BlockBreakProgressUpdateEvent;
import io.papermc.paper.event.block.BlockFailedDispenseEvent;
import io.papermc.paper.event.block.BlockPreDispenseEvent;
import io.papermc.paper.event.block.CompostItemEvent;
import io.papermc.paper.event.block.DragonEggFormEvent;
import io.papermc.paper.event.block.PlayerShearBlockEvent;
import io.papermc.paper.event.block.TargetHitEvent;
import io.papermc.paper.event.block.VaultChangeStateEvent;
import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameEvent;
import org.bukkit.Instrument;
import org.bukkit.NamespacedKey;
import org.bukkit.Note;
import org.bukkit.Registry;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.Vault;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Raider;
import org.bukkit.event.Event;
import org.bukkit.event.block.BellResonateEvent;
import org.bukkit.event.block.BellRingEvent;
import org.bukkit.event.block.BlockCanBuildEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDispenseArmorEvent;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.block.BlockShearEntityEvent;
import org.bukkit.event.block.CauldronLevelChangeEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.block.FluidLevelChangeEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.block.NotePlayEvent;
import org.bukkit.event.block.SculkBloomEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.block.VaultDisplayItemEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import static dev.soulshale.bukkit.Events.str;
import static dev.soulshale.bukkit.Events.uuid;
import static dev.soulshale.bukkit.Events.world;
import static dev.soulshale.bukkit.WorldEvents.block;
import static dev.soulshale.bukkit.WorldEvents.pos;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * Native block events of ABI 1.2 → Bukkit and Paper block events: redstone, note blocks, bells,
 * TNT, sponges, cauldrons, physics, digging, dispensers, vibrations, vaults, beacons, targets,
 * composters and more.
 */
final class BlockSystemEvents {
    private BlockSystemEvents() {}

    static void kinds(Map<Class<? extends Event>, Integer> m) {
        m.put(BlockRedstoneEvent.class, SsEvents.event.BLOCK_REDSTONE);
        m.put(NotePlayEvent.class, SsEvents.event.NOTE_PLAY);
        m.put(BellRingEvent.class, SsEvents.event.BELL_RING);
        m.put(io.papermc.paper.event.block.BellRingEvent.class, SsEvents.event.BELL_RING);
        m.put(BellResonateEvent.class, SsEvents.event.BELL_RESONATE);
        m.put(BellRevealRaiderEvent.class, SsEvents.event.BELL_RESONATE);
        m.put(TNTPrimeEvent.class, SsEvents.event.TNT_PRIME);
        m.put(com.destroystokyo.paper.event.block.TNTPrimeEvent.class, SsEvents.event.TNT_PRIME);
        m.put(SpongeAbsorbEvent.class, SsEvents.event.SPONGE_ABSORB);
        m.put(MoistureChangeEvent.class, SsEvents.event.MOISTURE_CHANGE);
        m.put(CauldronLevelChangeEvent.class, SsEvents.event.CAULDRON_LEVEL_CHANGE);
        m.put(FluidLevelChangeEvent.class, SsEvents.event.FLUID_LEVEL_CHANGE);
        m.put(BlockPhysicsEvent.class, SsEvents.event.BLOCK_PHYSICS);
        m.put(BlockDamageEvent.class, SsEvents.event.BLOCK_DAMAGE);
        m.put(BlockDamageAbortEvent.class, SsEvents.event.BLOCK_DAMAGE_ABORT);
        m.put(BlockCanBuildEvent.class, SsEvents.event.BLOCK_CAN_BUILD);
        m.put(BlockDispenseArmorEvent.class, SsEvents.event.BLOCK_DISPENSE_ARMOR);
        m.put(BlockShearEntityEvent.class, SsEvents.event.BLOCK_SHEAR_ENTITY);
        m.put(BlockDispenseLootEvent.class, SsEvents.event.BLOCK_DISPENSE_LOOT);
        m.put(EntityBlockFormEvent.class, SsEvents.event.ENTITY_BLOCK_FORM);
        m.put(SculkBloomEvent.class, SsEvents.event.SCULK_BLOOM);
        m.put(VaultDisplayItemEvent.class, SsEvents.event.VAULT_DISPLAY_ITEM);
        m.put(VaultChangeStateEvent.class, SsEvents.event.VAULT_CHANGE_STATE);
        m.put(BeaconActivatedEvent.class, SsEvents.event.BEACON_ACTIVATE);
        m.put(BeaconDeactivatedEvent.class, SsEvents.event.BEACON_DEACTIVATE);
        m.put(BeaconEffectEvent.class, SsEvents.event.BEACON_APPLY_EFFECT);
        m.put(BlockBreakBlockEvent.class, SsEvents.event.BLOCK_BREAK_BLOCK);
        m.put(BlockBreakProgressUpdateEvent.class, SsEvents.event.BLOCK_BREAK_PROGRESS);
        m.put(BlockFailedDispenseEvent.class, SsEvents.event.BLOCK_FAILED_DISPENSE);
        m.put(BlockPreDispenseEvent.class, SsEvents.event.BLOCK_PRE_DISPENSE);
        m.put(DragonEggFormEvent.class, SsEvents.event.DRAGON_EGG_FORM);
        m.put(PlayerShearBlockEvent.class, SsEvents.event.PLAYER_SHEAR_BLOCK);
        m.put(TargetHitEvent.class, SsEvents.event.TARGET_HIT);
        m.put(BlockDestroyEvent.class, SsEvents.event.BLOCK_DESTROY);
        m.put(CompostItemEvent.class, SsEvents.event.COMPOST_ITEM);
    }

    static Events.State create(int kind, MemorySegment h) {
        return switch (kind) {
            case SsEvents.event.BLOCK_REDSTONE -> redstone(h.reinterpret(SsEvents.RedstoneEvent.SIZE));
            case SsEvents.event.NOTE_PLAY -> note(h.reinterpret(SsEvents.NotePlayEvent.SIZE));
            case SsEvents.event.BELL_RING -> bell(h.reinterpret(SsEvents.BellRingEvent.SIZE));
            case SsEvents.event.BELL_RESONATE -> resonate(h.reinterpret(SsEvents.BellResonateEvent.SIZE));
            case SsEvents.event.TNT_PRIME -> tnt(h.reinterpret(SsEvents.TntPrimeEvent.SIZE));
            case SsEvents.event.SPONGE_ABSORB -> sponge(h.reinterpret(SsEvents.SpongeAbsorbEvent.SIZE));
            case SsEvents.event.MOISTURE_CHANGE, SsEvents.event.FLUID_LEVEL_CHANGE, SsEvents.event.DRAGON_EGG_FORM ->
                    change(kind, h.reinterpret(SsEvents.BlockChangeEvent.SIZE));
            case SsEvents.event.CAULDRON_LEVEL_CHANGE -> cauldron(h.reinterpret(SsEvents.CauldronEvent.SIZE));
            case SsEvents.event.BLOCK_PHYSICS -> physics(h.reinterpret(SsEvents.PhysicsEvent.SIZE));
            case SsEvents.event.BLOCK_DAMAGE, SsEvents.event.BLOCK_DAMAGE_ABORT ->
                    damage(kind, h.reinterpret(SsEvents.BlockDamageEvent.SIZE));
            case SsEvents.event.BLOCK_CAN_BUILD -> canBuild(h.reinterpret(SsEvents.CanBuildEvent.SIZE));
            case SsEvents.event.BLOCK_DISPENSE_ARMOR, SsEvents.event.BLOCK_SHEAR_ENTITY ->
                    dispenseEntity(kind, h.reinterpret(SsEvents.DispenseEntityEvent.SIZE));
            case SsEvents.event.BLOCK_DISPENSE_LOOT -> dispenseLoot(h.reinterpret(SsEvents.LootEvent.SIZE));
            case SsEvents.event.ENTITY_BLOCK_FORM -> entityForm(h.reinterpret(SsEvents.EntityBlockFormEvent.SIZE));
            case SsEvents.event.SCULK_BLOOM -> bloom(h.reinterpret(SsEvents.SculkBloomEvent.SIZE));
            case SsEvents.event.VAULT_DISPLAY_ITEM -> vaultItem(h.reinterpret(SsEvents.BlockItemEvent.SIZE));
            case SsEvents.event.VAULT_CHANGE_STATE -> vaultState(h.reinterpret(SsEvents.PlayerBlockChangeEvent.SIZE));
            case SsEvents.event.BEACON_ACTIVATE, SsEvents.event.BEACON_DEACTIVATE, SsEvents.event.BLOCK_FAILED_DISPENSE ->
                    plain(kind, h.reinterpret(SsEvents.PlayerBlockEvent.SIZE));
            case SsEvents.event.BEACON_APPLY_EFFECT -> beacon(h.reinterpret(SsEvents.BeaconApplyEvent.SIZE));
            default -> BlockSystemEventsMore.create(kind, h);
        };
    }

    static VWorld w(MemorySegment e, long worldOffset) {
        return world(e, worldOffset);
    }

    private static Events.State redstone(MemorySegment e) {
        VWorld w = w(e, SsEvents.RedstoneEvent.world);
        if (w == null || !Events.listens(BlockRedstoneEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.RedstoneEvent.pos));
        var event = new BlockRedstoneEvent(block, e.get(JAVA_INT, SsEvents.RedstoneEvent.old_power),
                e.get(JAVA_INT, SsEvents.RedstoneEvent.new_power));
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.RedstoneEvent.new_power, event.getNewCurrent()));
    }

    /** The Bukkit instrument of a note block's {@code instrument} value. */
    static Instrument instrument(String name) {
        return switch (name) {
            case "harp" -> Instrument.PIANO;
            case "basedrum" -> Instrument.BASS_DRUM;
            case "snare" -> Instrument.SNARE_DRUM;
            case "hat" -> Instrument.STICKS;
            case "bass" -> Instrument.BASS_GUITAR;
            case "cow_bell" -> Instrument.COW_BELL;
            default -> {
                try {
                    yield Instrument.valueOf(name.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    yield Instrument.PIANO;
                }
            }
        };
    }

    private static Events.State note(MemorySegment e) {
        VWorld w = w(e, SsEvents.NotePlayEvent.world);
        if (w == null || !Events.listens(NotePlayEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.NotePlayEvent.pos));
        int note = Math.clamp(e.get(JAVA_INT, SsEvents.NotePlayEvent.note), 0, 24);
        var event = new NotePlayEvent(block, instrument(str(e, SsEvents.NotePlayEvent.instrument)), new Note(note));
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.NotePlayEvent.note, event.getNote().getId()));
    }

    private static Events.State bell(MemorySegment e) {
        VWorld w = w(e, SsEvents.BellRingEvent.world);
        if (w == null || !EventStates.listens(BellRingEvent.class, io.papermc.paper.event.block.BellRingEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.BellRingEvent.pos));
        BlockFace face = WorldEvents.face(e.get(JAVA_INT, SsEvents.BellRingEvent.face));
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.BellRingEvent.entity), null);
        List<Event> events = new ArrayList<>();
        if (Events.listens(io.papermc.paper.event.block.BellRingEvent.class)) {
            events.add(new io.papermc.paper.event.block.BellRingEvent(block, face, entity));
        }
        if (Events.listens(BellRingEvent.class)) {
            events.add(new BellRingEvent(block, face, entity));
        }
        return new EventStates.Fire(e, events, null);
    }

    private static Events.State resonate(MemorySegment e) {
        VWorld w = w(e, SsEvents.BellResonateEvent.world);
        if (w == null || !EventStates.listens(BellResonateEvent.class, BellRevealRaiderEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.BellResonateEvent.pos));
        int n = WorldEvents.count(e, SsEvents.BellResonateEvent.raiders);
        MemorySegment ids = WorldEvents.items(e, SsEvents.BellResonateEvent.raiders, 16);
        List<UUID> uuids = new ArrayList<>(n);
        List<LivingEntity> raiders = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            UUID id = uuid(ids, i * 16L);
            uuids.add(id);
            if (WorldEvents.entity(w, id, null) instanceof LivingEntity l) {
                raiders.add(l);
            } else {
                raiders.add(null);
            }
        }
        var resonate = new BellResonateEvent(block, new ArrayList<>(raiders.stream().filter(r -> r != null).toList()));
        List<BellRevealRaiderEvent> reveals = new ArrayList<>();
        List<Event> events = new ArrayList<>();
        if (Events.listens(BellResonateEvent.class)) {
            events.add(resonate);
        }
        if (Events.listens(BellRevealRaiderEvent.class)) {
            for (LivingEntity r : raiders) {
                if (r instanceof Raider raider) {
                    BellRevealRaiderEvent reveal = new BellRevealRaiderEvent(block, raider);
                    reveals.add(reveal);
                    events.add(reveal);
                }
            }
        }
        MemorySegment mask = e.get(java.lang.foreign.ValueLayout.ADDRESS,
                SsEvents.BellResonateEvent.reveal + dev.soulshale.jvm.abi.SsCore.Items.ptr).reinterpret(4L * n);
        return new EventStates.Fire(e, events, () -> {
            for (int i = 0; i < n; i++) {
                LivingEntity r = raiders.get(i);
                boolean keep = r == null || resonate.getResonatedEntities().contains(r);
                for (BellRevealRaiderEvent reveal : reveals) {
                    if (reveal.getEntity().equals(r) && reveal.isCancelled()) {
                        keep = false;
                    }
                }
                mask.setAtIndex(JAVA_INT, i, keep ? 1 : 0);
            }
        });
    }

    private static Events.State tnt(MemorySegment e) {
        VWorld w = w(e, SsEvents.TntPrimeEvent.world);
        if (w == null
                || !EventStates.listens(TNTPrimeEvent.class, com.destroystokyo.paper.event.block.TNTPrimeEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.TntPrimeEvent.pos));
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.TntPrimeEvent.entity), null);
        Block source = e.get(JAVA_INT, SsEvents.TntPrimeEvent.has_source) != 0
                ? block(w, pos(e, SsEvents.TntPrimeEvent.source)) : null;
        int cause = e.get(JAVA_INT, SsEvents.TntPrimeEvent.cause);
        TNTPrimeEvent.PrimeCause primeCause = switch (cause) {
            case SsEvents.tnt_cause.REDSTONE -> TNTPrimeEvent.PrimeCause.REDSTONE;
            case SsEvents.tnt_cause.PLAYER -> TNTPrimeEvent.PrimeCause.PLAYER;
            case SsEvents.tnt_cause.EXPLOSION -> TNTPrimeEvent.PrimeCause.EXPLOSION;
            case SsEvents.tnt_cause.PROJECTILE -> TNTPrimeEvent.PrimeCause.PROJECTILE;
            case SsEvents.tnt_cause.BLOCK_BREAK -> TNTPrimeEvent.PrimeCause.BLOCK_BREAK;
            case SsEvents.tnt_cause.DISPENSER -> TNTPrimeEvent.PrimeCause.DISPENSER;
            default -> TNTPrimeEvent.PrimeCause.FIRE;
        };
        List<Event> events = new ArrayList<>();
        if (Events.listens(TNTPrimeEvent.class)) {
            events.add(new TNTPrimeEvent(block, primeCause, entity, source));
        }
        if (Events.listens(com.destroystokyo.paper.event.block.TNTPrimeEvent.class)) {
            var reason = switch (cause) {
                case SsEvents.tnt_cause.REDSTONE -> com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.REDSTONE;
                case SsEvents.tnt_cause.EXPLOSION -> com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.EXPLOSION;
                case SsEvents.tnt_cause.PROJECTILE -> com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.PROJECTILE;
                case SsEvents.tnt_cause.PLAYER -> com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.ITEM;
                default -> com.destroystokyo.paper.event.block.TNTPrimeEvent.PrimeReason.FIRE;
            };
            events.add(new com.destroystokyo.paper.event.block.TNTPrimeEvent(block, reason, entity));
        }
        return new EventStates.Fire(e, events, null);
    }

    private static Events.State sponge(MemorySegment e) {
        VWorld w = w(e, SsEvents.SpongeAbsorbEvent.world);
        if (w == null || !Events.listens(SpongeAbsorbEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.SpongeAbsorbEvent.pos));
        List<Block> blocks = WorldEvents.blocks(w, e, SsEvents.SpongeAbsorbEvent.blocks);
        List<BlockState> states = new ArrayList<>(blocks.size());
        for (Block b : blocks) {
            // The water is gone afterwards: each state is the block as it will be (air).
            states.add(VBlockState.create(w, b.getX(), b.getY(), b.getZ(), 0));
        }
        var event = new SpongeAbsorbEvent(block, states);
        int n = blocks.size();
        MemorySegment mask = e.get(java.lang.foreign.ValueLayout.ADDRESS,
                SsEvents.SpongeAbsorbEvent.keep + dev.soulshale.jvm.abi.SsCore.Items.ptr).reinterpret(4L * n);
        return EventStates.Fire.of(e, event, () -> {
            for (int i = 0; i < n; i++) {
                Block b = blocks.get(i);
                boolean keep = event.getBlocks().stream().anyMatch(s -> s.getX() == b.getX() && s.getY() == b.getY()
                        && s.getZ() == b.getZ());
                mask.setAtIndex(JAVA_INT, i, keep ? 1 : 0);
            }
        });
    }

    private static Events.State change(int kind, MemorySegment e) {
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.MOISTURE_CHANGE -> MoistureChangeEvent.class;
            case SsEvents.event.FLUID_LEVEL_CHANGE -> FluidLevelChangeEvent.class;
            default -> DragonEggFormEvent.class;
        };
        VWorld w = w(e, SsEvents.BlockChangeEvent.world);
        if (w == null || !Events.listens(type)) {
            return null;
        }
        int[] p = pos(e, SsEvents.BlockChangeEvent.pos);
        Block block = block(w, p);
        int next = e.get(JAVA_INT, SsEvents.BlockChangeEvent.new_state);
        BlockState state = VBlockState.create(w, p[0], p[1], p[2], next);
        Event event = switch (kind) {
            case SsEvents.event.MOISTURE_CHANGE -> new MoistureChangeEvent(block, state);
            case SsEvents.event.FLUID_LEVEL_CHANGE -> new FluidLevelChangeEvent(block, VBlockData.of(next));
            default -> new DragonEggFormEvent(block, state, null);
        };
        return EventStates.Fire.of(e, event);
    }

    private static Events.State cauldron(MemorySegment e) {
        VWorld w = w(e, SsEvents.CauldronEvent.world);
        if (w == null || !Events.listens(CauldronLevelChangeEvent.class)) {
            return null;
        }
        int[] p = pos(e, SsEvents.CauldronEvent.pos);
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.CauldronEvent.entity), null);
        var reason = switch (e.get(JAVA_INT, SsEvents.CauldronEvent.reason)) {
            case SsEvents.cauldron_reason.BUCKET_FILL -> CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL;
            case SsEvents.cauldron_reason.BUCKET_EMPTY -> CauldronLevelChangeEvent.ChangeReason.BUCKET_EMPTY;
            case SsEvents.cauldron_reason.BOTTLE_FILL -> CauldronLevelChangeEvent.ChangeReason.BOTTLE_FILL;
            case SsEvents.cauldron_reason.BOTTLE_EMPTY -> CauldronLevelChangeEvent.ChangeReason.BOTTLE_EMPTY;
            case SsEvents.cauldron_reason.BANNER_WASH -> CauldronLevelChangeEvent.ChangeReason.BANNER_WASH;
            case SsEvents.cauldron_reason.ARMOR_WASH -> CauldronLevelChangeEvent.ChangeReason.ARMOR_WASH;
            case SsEvents.cauldron_reason.SHULKER_WASH -> CauldronLevelChangeEvent.ChangeReason.SHULKER_WASH;
            case SsEvents.cauldron_reason.EXTINGUISH -> CauldronLevelChangeEvent.ChangeReason.EXTINGUISH;
            case SsEvents.cauldron_reason.EVAPORATE -> CauldronLevelChangeEvent.ChangeReason.EVAPORATE;
            case SsEvents.cauldron_reason.NATURAL_FILL -> CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL;
            default -> CauldronLevelChangeEvent.ChangeReason.UNKNOWN;
        };
        BlockState next = VBlockState.create(w, p[0], p[1], p[2], e.get(JAVA_INT, SsEvents.CauldronEvent.new_state));
        return EventStates.Fire.of(e, new CauldronLevelChangeEvent(block(w, p), entity, reason, next));
    }

    private static Events.State physics(MemorySegment e) {
        VWorld w = w(e, SsEvents.PhysicsEvent.world);
        if (w == null || !Events.listens(BlockPhysicsEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.PhysicsEvent.pos));
        Block source = block(w, pos(e, SsEvents.PhysicsEvent.source));
        var data = VBlockData.of(e.get(JAVA_INT, SsEvents.PhysicsEvent.source_state));
        return EventStates.Fire.of(e, new BlockPhysicsEvent(block, data, source));
    }

    private static Events.State damage(int kind, MemorySegment e) {
        boolean abort = kind == SsEvents.event.BLOCK_DAMAGE_ABORT;
        VWorld w = w(e, SsEvents.BlockDamageEvent.world);
        Player player = Layer.server.players.get(uuid(e, SsEvents.BlockDamageEvent.player));
        if (w == null || player == null || !Events.listens(abort ? BlockDamageAbortEvent.class : BlockDamageEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.BlockDamageEvent.pos));
        ItemStack item = WorldEvents.stack(e, SsEvents.BlockDamageEvent.item);
        if (abort) {
            return EventStates.Fire.of(e, new BlockDamageAbortEvent(player, block, item));
        }
        var event = new BlockDamageEvent(player, block, WorldEvents.face(e.get(JAVA_INT, SsEvents.BlockDamageEvent.face)),
                item, e.get(JAVA_INT, SsEvents.BlockDamageEvent.insta_break) != 0);
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_INT, SsEvents.BlockDamageEvent.insta_break, event.getInstaBreak() ? 1 : 0));
    }

    private static Events.State canBuild(MemorySegment e) {
        VWorld w = w(e, SsEvents.CanBuildEvent.world);
        if (w == null || !Events.listens(BlockCanBuildEvent.class)) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.CanBuildEvent.player));
        Block block = block(w, pos(e, SsEvents.CanBuildEvent.pos));
        EquipmentSlot hand = e.get(JAVA_INT, SsEvents.CanBuildEvent.hand) == 0 ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        var event = new BlockCanBuildEvent(block, player, VBlockData.of(e.get(JAVA_INT, SsEvents.CanBuildEvent.state)),
                e.get(JAVA_INT, SsEvents.CanBuildEvent.buildable) != 0, hand);
        return EventStates.Fire.of(e, event,
                () -> e.set(JAVA_INT, SsEvents.CanBuildEvent.buildable, event.isBuildable() ? 1 : 0));
    }

    private static Events.State dispenseEntity(int kind, MemorySegment e) {
        boolean armor = kind == SsEvents.event.BLOCK_DISPENSE_ARMOR;
        VWorld w = w(e, SsEvents.DispenseEntityEvent.world);
        if (w == null || !Events.listens(armor ? BlockDispenseArmorEvent.class : BlockShearEntityEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.DispenseEntityEvent.pos));
        ItemStack item = WorldEvents.stack(e, SsEvents.DispenseEntityEvent.item);
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.DispenseEntityEvent.entity), null);
        if (armor) {
            return entity instanceof LivingEntity l ? EventStates.Fire.of(e, new BlockDispenseArmorEvent(block, item, l)) : null;
        }
        return entity == null ? null
                : EventStates.Fire.of(e, new BlockShearEntityEvent(block, entity, item,
                        WorldEvents.stacks(e, SsEvents.DispenseEntityEvent.drops)));
    }

    private static Events.State dispenseLoot(MemorySegment e) {
        VWorld w = w(e, SsEvents.LootEvent.world);
        if (w == null || !Events.listens(BlockDispenseLootEvent.class)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.LootEvent.pos));
        Player player = Layer.server.players.get(uuid(e, SsEvents.LootEvent.player));
        List<ItemStack> loot = WorldEvents.stacks(e, SsEvents.LootEvent.drops);
        List<ItemStack> before = copy(loot);
        var event = new BlockDispenseLootEvent(player, block, loot, lootTable(str(e, SsEvents.LootEvent.loot_table)));
        return EventStates.Fire.of(e, event, () -> {
            if (!event.getDispensedLoot().equals(before)) {
                WorldEvents.setStacks(e.get(java.lang.foreign.ValueLayout.ADDRESS, SsEvents.LootEvent.drops_out),
                        event.getDispensedLoot());
            }
        });
    }

    static List<ItemStack> copy(List<ItemStack> stacks) {
        List<ItemStack> out = new ArrayList<>(stacks.size());
        for (ItemStack s : stacks) {
            out.add(s == null ? null : s.clone());
        }
        return out;
    }

    static org.bukkit.loot.LootTable lootTable(String key) {
        NamespacedKey k = key.isEmpty() ? null : NamespacedKey.fromString(key);
        return k == null ? null : Layer.server.getLootTable(k);
    }

    static GameEvent gameEvent(MemorySegment e, long offset) {
        NamespacedKey key = NamespacedKey.fromString(WorldEvents.key(e, offset));
        return key == null ? null : Registry.GAME_EVENT.get(key);
    }

    private static Events.State entityForm(MemorySegment e) {
        VWorld w = w(e, SsEvents.EntityBlockFormEvent.world);
        if (w == null || !Events.listens(EntityBlockFormEvent.class)) {
            return null;
        }
        int[] p = pos(e, SsEvents.EntityBlockFormEvent.pos);
        Entity entity = WorldEvents.entity(w, uuid(e, SsEvents.EntityBlockFormEvent.entity), null);
        if (entity == null) {
            return null;
        }
        BlockState next = VBlockState.create(w, p[0], p[1], p[2], e.get(JAVA_INT, SsEvents.EntityBlockFormEvent.new_state));
        return EventStates.Fire.of(e, new EntityBlockFormEvent(entity, block(w, p), next));
    }

    private static Events.State bloom(MemorySegment e) {
        VWorld w = w(e, SsEvents.SculkBloomEvent.world);
        if (w == null || !Events.listens(SculkBloomEvent.class)) {
            return null;
        }
        var event = new SculkBloomEvent(block(w, pos(e, SsEvents.SculkBloomEvent.pos)),
                e.get(JAVA_INT, SsEvents.SculkBloomEvent.charge));
        return EventStates.Fire.of(e, event, () -> e.set(JAVA_INT, SsEvents.SculkBloomEvent.charge, event.getCharge()));
    }

    private static Events.State vaultItem(MemorySegment e) {
        VWorld w = w(e, SsEvents.BlockItemEvent.world);
        if (w == null || !Events.listens(VaultDisplayItemEvent.class)) {
            return null;
        }
        ItemStack item = WorldEvents.stack(e, SsEvents.BlockItemEvent.item);
        ItemStack[] written = {item == null ? null : item.clone()};
        var event = new VaultDisplayItemEvent(block(w, pos(e, SsEvents.BlockItemEvent.pos)), item);
        return EventStates.Fire.of(e, event, () -> {
            ItemStack now = event.getDisplayItem();
            if (now != null && !now.equals(written[0])) {
                written[0] = now.clone();
                e.set(JAVA_LONG, SsEvents.BlockItemEvent.item, Api.stack(VItemStack.snbt(now)));
            }
        });
    }

    private static Vault.State vault(int state) {
        String text = NativeAccess.stateName(state);
        int i = text == null ? -1 : text.indexOf("vault_state=");
        if (i < 0) {
            return Vault.State.INACTIVE;
        }
        String v = text.substring(i + "vault_state=".length()).split("[,\\]]")[0];
        try {
            return Vault.State.valueOf(v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return Vault.State.INACTIVE;
        }
    }

    private static Events.State vaultState(MemorySegment e) {
        VWorld w = w(e, SsEvents.PlayerBlockChangeEvent.world);
        if (w == null || !Events.listens(VaultChangeStateEvent.class)) {
            return null;
        }
        Player player = Layer.server.players.get(uuid(e, SsEvents.PlayerBlockChangeEvent.player));
        Block block = block(w, pos(e, SsEvents.PlayerBlockChangeEvent.pos));
        return EventStates.Fire.of(e, new VaultChangeStateEvent(block, player,
                vault(e.get(JAVA_INT, SsEvents.PlayerBlockChangeEvent.old_state)),
                vault(e.get(JAVA_INT, SsEvents.PlayerBlockChangeEvent.new_state))));
    }

    private static Events.State plain(int kind, MemorySegment e) {
        Class<? extends Event> type = switch (kind) {
            case SsEvents.event.BEACON_ACTIVATE -> BeaconActivatedEvent.class;
            case SsEvents.event.BEACON_DEACTIVATE -> BeaconDeactivatedEvent.class;
            default -> BlockFailedDispenseEvent.class;
        };
        VWorld w = w(e, SsEvents.PlayerBlockEvent.world);
        if (w == null || !Events.listens(type)) {
            return null;
        }
        Block block = block(w, pos(e, SsEvents.PlayerBlockEvent.pos));
        Event event = switch (kind) {
            case SsEvents.event.BEACON_ACTIVATE -> new BeaconActivatedEvent(block);
            case SsEvents.event.BEACON_DEACTIVATE -> new BeaconDeactivatedEvent(block);
            default -> new BlockFailedDispenseEvent(block);
        };
        return EventStates.Fire.of(e, event);
    }

    private static Events.State beacon(MemorySegment e) {
        VWorld w = w(e, SsEvents.BeaconApplyEvent.world);
        Player player = Layer.server.players.get(uuid(e, SsEvents.BeaconApplyEvent.player));
        if (w == null || player == null || !Events.listens(BeaconEffectEvent.class)) {
            return null;
        }
        NamespacedKey key = NamespacedKey.fromString(WorldEvents.key(e, SsEvents.BeaconApplyEvent.effect));
        PotionEffectType type = key == null ? null : Registry.MOB_EFFECT.get(key);
        if (type == null) {
            return null;
        }
        var effect = new PotionEffect(type, e.get(JAVA_INT, SsEvents.BeaconApplyEvent.duration),
                e.get(JAVA_INT, SsEvents.BeaconApplyEvent.amplifier), true, true);
        var event = new BeaconEffectEvent(block(w, pos(e, SsEvents.BeaconApplyEvent.pos)), effect, player,
                e.get(JAVA_INT, SsEvents.BeaconApplyEvent.primary) != 0);
        return EventStates.Fire.of(e, event, () -> {
            PotionEffect now = event.getEffect();
            if (now != null) {
                e.set(JAVA_INT, SsEvents.BeaconApplyEvent.amplifier, now.getAmplifier());
                e.set(JAVA_INT, SsEvents.BeaconApplyEvent.duration, now.getDuration());
            }
        });
    }
}
