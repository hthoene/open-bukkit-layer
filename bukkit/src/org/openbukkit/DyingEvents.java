// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static org.openbukkit.Events.str;
import static org.openbukkit.Events.uuid;
import static org.openbukkit.Events.world;

import java.lang.foreign.MemorySegment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.kyori.adventure.text.Component;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.openbukkit.abi.*;

/**
 * {@code EntityDeathEvent} and {@code PlayerDeathEvent} on servers that ask before anything of a
 * death happens (events 1.50): a cancelled one leaves the victim as it was, everything else a
 * listener sets goes back in one answer. Older servers: {@link PlayerDeath} and the drops event.
 */
final class DyingEvents {
    private DyingEvents() {}

    /** Where a record has its sound and the rest both events share. */
    private record Fields(
            long drops,
            long dropsOut,
            long experience,
            long sound,
            long category,
            long volume,
            long pitch,
            long plays,
            long revive) {}

    private static final Fields MOB = new Fields(
            SoulEvents.EntityDyingEvent.drops,
            SoulEvents.EntityDyingEvent.drops_out,
            SoulEvents.EntityDyingEvent.experience,
            SoulEvents.EntityDyingEvent.sound,
            SoulEvents.EntityDyingEvent.sound_source,
            SoulEvents.EntityDyingEvent.sound_volume,
            SoulEvents.EntityDyingEvent.sound_pitch,
            SoulEvents.EntityDyingEvent.play_sound,
            SoulEvents.EntityDyingEvent.revive_health);

    private static final Fields PLAYER = new Fields(
            SoulEvents.PlayerDeathEvent.drops,
            SoulEvents.PlayerDeathEvent.drops_out,
            SoulEvents.PlayerDeathEvent.experience,
            SoulEvents.PlayerDeathEvent.sound,
            SoulEvents.PlayerDeathEvent.sound_source,
            SoulEvents.PlayerDeathEvent.sound_volume,
            SoulEvents.PlayerDeathEvent.sound_pitch,
            SoulEvents.PlayerDeathEvent.play_sound,
            SoulEvents.PlayerDeathEvent.revive_health);

    /** The native kind of {@code EntityDeathEvent}. */
    static int kind() {
        return NativeProps.hasEvents50() ? SoulEvents.EVENT_ENTITY_DYING : SoulEvents.EVENT_ENTITY_DROPS;
    }

    /** A dying mob or armor stand. */
    static Events.State mob(MemorySegment e) {
        if (!Events.listens(EntityDeathEvent.class)) {
            return null;
        }
        VWorld w = world(e, SoulEvents.EntityDyingEvent.world);
        String type = WorldEvents.key(e, SoulEvents.EntityDyingEvent.kind);
        if (!(WorldEvents.entity(w, uuid(e, SoulEvents.EntityDyingEvent.entity), type)
                instanceof LivingEntity victim)) {
            return null;
        }
        DamageSource source = source(
                victim,
                WorldEvents.key(e, SoulEvents.EntityDyingEvent.damage_type),
                WorldEvents.entity(w, uuid(e, SoulEvents.EntityDyingEvent.killer), null));
        return new State<>(
                e,
                MOB,
                new EntityDeathEvent(
                        victim, source, WorldEvents.stacks(e, MOB.drops), e.get(JAVA_INT, MOB.experience)));
    }

    /** A dying player. */
    static Events.State player(MemorySegment e) {
        VPlayer player = Layer.server.players.get(uuid(e, SoulEvents.PlayerDeathEvent.player));
        if (player == null || !Events.listens(EntityDeathEvent.class)) {
            return null;
        }
        VWorld w = world(e, SoulEvents.PlayerDeathEvent.world);
        DamageSource source = source(
                player,
                WorldEvents.key(e, SoulEvents.PlayerDeathEvent.damage_type),
                WorldEvents.entity(w, uuid(e, SoulEvents.PlayerDeathEvent.killer), null));
        boolean shown = !str(e, SoulEvents.PlayerDeathEvent.message).isEmpty();
        boolean keep = e.get(JAVA_INT, SoulEvents.PlayerDeathEvent.keep_inventory) != 0;
        var event = new PlayerDeathEvent(
                player,
                source,
                WorldEvents.stacks(e, PLAYER.drops),
                e.get(JAVA_INT, PLAYER.experience),
                0,
                Events.fromJson(str(e, SoulEvents.PlayerDeathEvent.full_message)),
                shown);
        event.setKeepInventory(keep);
        event.setKeepLevel(keep);
        return new PlayerState(e, event, shown, keep);
    }

    /**
     * The source of the death: that of the victim's last damage where it was this hit, which also
     * names the direct entity, else one of the type and the killer.
     */
    private static DamageSource source(LivingEntity victim, String type, Entity killer) {
        WorldEvents.lastDamage(victim, type, killer);
        EntityDamageEvent last = victim.getLastDamageCause();
        DamageSource source = WorldEvents.source(type, killer);
        return last != null
                        && last.getDamageSource().getDamageType().equals(source.getDamageType())
                        && Objects.equals(last.getDamageSource().getCausingEntity(), killer)
                ? last.getDamageSource()
                : source;
    }

    private static SoundCategory category(int source) {
        for (SoundCategory c : SoundCategory.values()) {
            if (VPlayerDisplay.source(c) == source) {
                return c;
            }
        }
        return SoundCategory.MASTER;
    }

    /** One death through the priorities. */
    private static class State<E extends EntityDeathEvent> extends Events.State {
        final E event;
        private final Fields at;
        /** The sound the server's event holds. */
        private final Sound sound;

        /** What drops when nothing is written. */
        final List<ItemStack> original;

        State(MemorySegment e, Fields at, E event) {
            super(e);
            this.at = at;
            this.event = event;
            original = WorldEvents.copies(event.getDrops());
            sound = BlockFacts.sound(e.get(JAVA_INT, at.sound));
            event.setDeathSound(sound);
            event.setDeathSoundCategory(category(e.get(JAVA_INT, at.category)));
            event.setDeathSoundVolume(e.get(JAVA_FLOAT, at.volume));
            event.setDeathSoundPitch(e.get(JAVA_FLOAT, at.pitch));
            event.setShouldPlayDeathSound(e.get(JAVA_INT, at.plays) != 0 && !ApiEvents.killing(event.getEntity()));
            event.setReviveHealth(e.get(JAVA_DOUBLE, at.revive));
            event.setCancelled(cancelled());
        }

        @Override
        void adopt(boolean cancelled) {
            event.setCancelled(cancelled);
        }

        /** The experience that drops. */
        int experience() {
            return event.getDroppedExp();
        }

        /** What other plugins of the server read between the priorities. */
        void write() {
            cancel(event.isCancelled());
            header.set(JAVA_INT, at.experience, Math.max(0, experience()));
            header.set(JAVA_DOUBLE, at.revive, event.getReviveHealth());
            boolean plays = event.shouldPlayDeathSound()
                    && event.getDeathSound() != null
                    && event.getDeathSoundCategory() != null;
            header.set(JAVA_INT, at.plays, plays ? 1 : 0);
            if (plays) {
                if (!event.getDeathSound().equals(sound)) {
                    String key = org.bukkit.Registry.SOUND_EVENT
                            .getKeyOrThrow(event.getDeathSound())
                            .toString();
                    header.set(JAVA_INT, at.sound, Api.key(key));
                }
                header.set(JAVA_INT, at.category, VPlayerDisplay.source(event.getDeathSoundCategory()));
                header.set(JAVA_FLOAT, at.volume, event.getDeathSoundVolume());
                header.set(JAVA_FLOAT, at.pitch, event.getDeathSoundPitch());
            }
        }

        final void drops(List<ItemStack> implied) {
            if (!event.getDrops().equals(implied)) {
                WorldEvents.setStacks(header.get(ADDRESS, at.dropsOut), event.getDrops());
            }
        }

        @Override
        final void stage(EventPriority p) {
            Layer.server.pluginManager.call(event, p);
            write();
        }

        @Override
        void done() {
            cancel(event.isCancelled());
            if (event.isCancelled()) {
                return;
            }
            drops(original);
            if (event.getEntity() instanceof ArmorStand stand && ApiEvents.killing(stand)) {
                // as Paper: a plugin's kill of an armor stand puts it in the dying pose after its death event
                ApiEvents.pose(stand, Pose.STANDING, Pose.DYING);
            }
        }
    }

    /** A player's death: also its message, the inventory and the level. */
    private static final class PlayerState extends State<PlayerDeathEvent> {
        private final boolean shown;
        private final boolean ruled;
        private final Component message;

        PlayerState(MemorySegment e, PlayerDeathEvent event, boolean shown, boolean ruled) {
            super(e, PLAYER, event);
            this.shown = shown;
            this.ruled = ruled;
            message = event.deathMessage();
        }

        @Override
        int experience() {
            return event.shouldDropExperience() ? event.getDroppedExp() : 0;
        }

        /** Whether the player keeps only some items: the server keeps all, the rest is taken here. */
        private boolean keepsSome() {
            return !event.getKeepInventory() && !event.getItemsToKeep().isEmpty();
        }

        @Override
        void write() {
            super.write();
            boolean keep = event.getKeepInventory() || keepsSome();
            header.set(JAVA_INT, SoulEvents.PlayerDeathEvent.keep_inventory, keep ? 1 : 0);
            header.set(
                    JAVA_INT,
                    SoulEvents.PlayerDeathEvent.level_fate,
                    event.getKeepLevel() ? SoulEvents.LEVEL_FATE_KEEP : SoulEvents.LEVEL_FATE_RESET);
            header.set(JAVA_INT, SoulEvents.PlayerDeathEvent.new_level, event.getNewLevel());
            header.set(JAVA_INT, SoulEvents.PlayerDeathEvent.new_total_experience, event.getNewTotalExp());
            header.set(JAVA_INT, SoulEvents.PlayerDeathEvent.new_experience, event.getNewExp());
        }

        @Override
        void done() {
            cancel(event.isCancelled());
            if (event.isCancelled()) {
                return;
            }
            boolean show = event.getShowDeathMessages();
            Component now = show ? event.deathMessage() : null;
            if (!Objects.equals(now, shown ? message : null)) {
                text(SoulEvents.PlayerDeathEvent.message_out, now);
            }
            if (show && event.deathScreenMessageOverride() != null) {
                text(SoulEvents.PlayerDeathEvent.screen_message_out, event.deathScreenMessageOverride());
            }
            // The server drops the inventory it takes from the player, and nothing of a kept one.
            boolean takes = !event.getKeepInventory() && !keepsSome();
            if (takes && ruled) {
                WorldEvents.setStacks(header.get(ADDRESS, PLAYER.dropsOut), event.getDrops());
            } else {
                drops(takes ? original : List.of());
            }
            if (keepsSome()) {
                keepItems();
            }
        }

        private void text(long out, Component text) {
            Events.setText(header.get(ADDRESS, out), text == null ? "" : Texts.json(text), SoulCore.TEXT_FORMAT_JSON);
        }

        /**
         * {@code getItemsToKeep}: those the player has stay in their slots, the others are added to
         * its inventory; everything else leaves it.
         */
        private void keepItems() {
            Player player = event.getEntity();
            var inventory = player.getInventory();
            List<ItemStack> kept = new ArrayList<>(event.getItemsToKeep());
            kept.removeIf(stack -> stack == null || stack.isEmpty());
            for (int i = 0; i < inventory.getSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (stack != null && !stack.isEmpty() && !kept.remove(stack)) {
                    inventory.setItem(i, null);
                }
            }
            kept.forEach(inventory::addItem);
        }
    }
}
