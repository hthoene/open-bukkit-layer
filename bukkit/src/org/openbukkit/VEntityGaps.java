// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static org.openbukkit.VEntityKinds.b;
import static org.openbukkit.VEntityKinds.bool;
import static org.openbukkit.VEntityKinds.merge;
import static org.openbukkit.VEntityKinds.nbt;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Ocelot;
import org.bukkit.entity.Warden;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

/**
 * Entity kinds of the API gaps plugins call most (#587): the warden's anger ({@code anger}), an
 * allay's duplication, fireball directions, mannequin profiles and the methods of former entity
 * variants (ocelot cat types, zombie villagers). All as Vanilla saves and moves the entity.
 */
final class VEntityGaps {
    private VEntityGaps() {}

    static void register() {
        VEntityKinds.register(Warden.class, KWardenAnger.class);
        VEntityKinds.register(Allay.class, KAllayDuplication.class);
        VEntityKinds.register(Ocelot.class, KOcelotType.class);
        VEntityKinds.register(Fireball.class, KFireballMovement.class);
        VEntityKinds.register(Zombie.class, KZombieVillager.class);
        VEntityKinds.register(Mannequin.class, KMannequinProfile.class);
    }

    // ----- Warden anger: AngerManagement as saved ({anger: {suspects: [{uuid, anger}]}})

    public interface KWardenAnger extends Warden {
        /** {@code AngerLevel.AGITATED} and {@code AngerLevel.ANGRY}: their minimum anger. */
        int AGITATED = 40;

        int ANGRY = 80;

        /** The suspects with their anger, the angriest first; angry players before others as Vanilla sorts them. */
        private List<Map.Entry<UUID, Integer>> suspects() {
            List<Map.Entry<UUID, Integer>> out = new ArrayList<>();
            if (nbt(this).get("anger") instanceof Map<?, ?> a && a.get("suspects") instanceof List<?> l) {
                for (Object o : l) {
                    if (o instanceof Map<?, ?> s
                            && VEntityKinds.uuid(s.get("uuid")) instanceof UUID id
                            && s.get("anger") instanceof Number n
                            && n.intValue() >= 0) {
                        out.add(Map.entry(id, n.intValue()));
                    }
                }
            }
            out.sort((x, y) -> {
                boolean xp = angryPlayer(x);
                boolean yp = angryPlayer(y);
                return xp != yp ? (xp ? -1 : 1) : Integer.compare(y.getValue(), x.getValue());
            });
            return out;
        }

        private static boolean angryPlayer(Map.Entry<UUID, Integer> s) {
            return ANGRY <= s.getValue() && VEntityKinds.entity(s.getKey()) instanceof HumanEntity;
        }

        private void saveSuspects(List<Map.Entry<UUID, Integer>> suspects) {
            List<Object> list = new ArrayList<>();
            for (Map.Entry<UUID, Integer> s : suspects) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("uuid", VEntityKinds.uuidNbt(s.getKey()));
                c.put("anger", s.getValue());
                list.add(c);
            }
            Map<String, Object> anger = new LinkedHashMap<>();
            anger.put("suspects", list);
            merge(this, "anger", anger);
        }

        private void putAnger(Entity entity, int anger) {
            UUID id = VEntityKinds.notNull(entity, "Entity").getUniqueId();
            List<Map.Entry<UUID, Integer>> suspects = new ArrayList<>(suspects());
            suspects.removeIf(s -> s.getKey().equals(id));
            if (anger > 0) {
                // AngerManagement.MAX_ANGER.
                suspects.add(Map.entry(id, Math.min(anger, 150)));
            }
            saveSuspects(suspects);
        }

        @Override
        default int getAnger() {
            return getHighestAnger();
        }

        @Override
        default int getAnger(Entity entity) {
            UUID id = VEntityKinds.notNull(entity, "Entity").getUniqueId();
            return suspects().stream()
                    .filter(s -> s.getKey().equals(id))
                    .mapToInt(Map.Entry::getValue)
                    .findFirst()
                    .orElse(0);
        }

        @Override
        default int getHighestAnger() {
            return suspects().stream().mapToInt(Map.Entry::getValue).max().orElse(0);
        }

        @Override
        default void increaseAnger(Entity entity, int increase) {
            putAnger(entity, Math.max(0, getAnger(entity) + increase));
        }

        @Override
        default void setAnger(Entity entity, int anger) {
            putAnger(entity, Math.max(0, anger));
        }

        @Override
        default void clearAnger(Entity entity) {
            putAnger(entity, 0);
        }

        @Override
        default LivingEntity getEntityAngryAt() {
            if (getAngerLevel() != Warden.AngerLevel.ANGRY) {
                return null;
            }
            for (Map.Entry<UUID, Integer> s : suspects()) {
                if (VEntityKinds.entity(s.getKey()) instanceof LivingEntity l && !l.isDead()) {
                    return l;
                }
            }
            return null;
        }

        @Override
        default Warden.AngerLevel getAngerLevel() {
            int anger = getAnger();
            if (anger >= ANGRY) {
                return Warden.AngerLevel.ANGRY;
            }
            return anger >= AGITATED ? Warden.AngerLevel.AGITATED : Warden.AngerLevel.CALM;
        }
    }

    // ----- Allays

    public interface KAllayDuplication extends Allay {
        @Override
        default boolean canDuplicate() {
            return bool(this, "CanDuplicate", true);
        }

        @Override
        default void setCanDuplicate(boolean canDuplicate) {
            merge(this, "CanDuplicate", b(canDuplicate));
        }
    }

    // ----- Former entity variants

    public interface KOcelotType extends Ocelot {
        @Override
        @SuppressWarnings("deprecation")
        default Ocelot.Type getCatType() {
            return Ocelot.Type.WILD_OCELOT;
        }

        @Override
        @SuppressWarnings("deprecation")
        default void setCatType(Ocelot.Type type) {
            if (type != Ocelot.Type.WILD_OCELOT) {
                throw new IllegalArgumentException("Cats are now a different entity!");
            }
        }
    }

    public interface KZombieVillager extends Zombie {
        @Override
        @SuppressWarnings("deprecation")
        default boolean isVillager() {
            return getType() == EntityType.ZOMBIE_VILLAGER;
        }

        @Override
        @SuppressWarnings("deprecation")
        default void setVillager(boolean villager) {
            throw new UnsupportedOperationException("Not supported.");
        }
    }

    // ----- Fireballs: the acceleration is the movement (assignDirectionalMovement)

    public interface KFireballMovement extends Fireball {
        @Override
        default Vector getAcceleration() {
            return getVelocity();
        }

        @Override
        default void setAcceleration(Vector acceleration) {
            VEntityKinds.notNull(acceleration, "Vector acceleration");
            double length = acceleration.length();
            setVelocity(
                    length == 0
                            ? new Vector()
                            : acceleration.clone().normalize().multiply(length));
        }

        @Override
        default Vector getDirection() {
            return getAcceleration();
        }

        @Override
        default void setDirection(Vector direction) {
            VEntityKinds.notNull(direction, "Vector direction");
            if (direction.isZero()) {
                setVelocity(direction.clone());
                return;
            }
            setAcceleration(direction.clone().normalize().multiply(getVelocity().length()));
        }

        @Override
        @SuppressWarnings("deprecation")
        default Vector getPower() {
            return getAcceleration();
        }

        @Override
        @SuppressWarnings("deprecation")
        default void setPower(Vector power) {
            setAcceleration(power);
        }
    }

    // ----- Mannequins

    public interface KMannequinProfile extends Mannequin {
        @Override
        default ResolvableProfile getProfile() {
            Object p = nbt(this).get("profile");
            return (ResolvableProfile) VComponents.read("minecraft:profile", p != null ? p : Map.of());
        }

        @Override
        default void setProfile(ResolvableProfile profile) {
            merge(this, "profile", VComponents.write("minecraft:profile", VEntityKinds.notNull(profile, "Profile")));
        }
    }
}
