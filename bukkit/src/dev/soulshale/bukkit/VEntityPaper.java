// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import dev.soulshale.jvm.Native;
import dev.soulshale.jvm.abi.SsCore;
import dev.soulshale.jvm.abi.SsEntities;
import java.lang.foreign.MemorySegment;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Explosive;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.Mob;
import org.bukkit.entity.SmallFireball;
import org.bukkit.entity.TNTPrimed;

import static java.lang.foreign.ValueLayout.JAVA_LONG;

/**
 * The entity state Paper adds to Vanilla's, which the server gives its behaviour
 * ({@code soulshale.entities} 2.5, newer than the generated bindings): whether a living entity
 * collides and its exemptions, whether a mob is aware, whether a fireball or primed TNT sets fire,
 * and a living entity's maximum air. A server without them keeps Vanilla's behaviour; setting
 * another value then fails instead of being kept without effect.
 */
final class VEntityPaper {
    private VEntityPaper() {}

    /** Whether the server has the properties (asked once the first is used). */
    private static final class On {
        static final boolean ON = !Native.table(SsEntities.NAME, SsEntities.MAJOR, 5).equals(MemorySegment.NULL);
    }

    static final int COLLIDABLE = 51;
    static final int AWARE = 52;
    static final int INCENDIARY = 53;
    static final int MAX_AIR = 54;
    static final int COLLIDABLE_EXEMPT = 12;

    /** The collidable exemptions plugins set, by entity: the server keeps them, this lists them. */
    private static final Map<UUID, Set<UUID>> EXEMPTIONS = new ConcurrentHashMap<>();

    static void register() {
        VEntityKinds.register(Mob.class, KAware.class);
        VEntityKinds.register(Explosive.class, KIncendiary.class);
    }

    static double get(Entity e, int prop, double vanilla) {
        if (!On.ON) {
            return vanilla;
        }
        Native.scratch();
        int[] status = new int[1];
        double value = Api.prop(e.getUniqueId(), prop, status);
        return status[0] == SsCore.status.OK ? value : vanilla;
    }

    static void set(Entity e, int prop, double value, double vanilla, String what) {
        if (!On.ON) {
            if (value != vanilla) {
                throw new UnsupportedOperationException("Soulshale: " + what + " needs a newer server");
            }
            return;
        }
        if (e instanceof VPlayer p) {
            p.set(prop, value);
        } else if (e instanceof VEntity v) {
            v.setProp(prop, value, what);
        } else {
            Native.scratch();
            Ctx.check(Api.setProp(e.getUniqueId(), prop, value), what);
        }
    }

    /** {@code getMaxAirSupply} of a type without a plugin's maximum. */
    static int vanillaMaxAir(Entity e) {
        return switch (e.getType()) {
            case DOLPHIN -> 4800;
            case AXOLOTL -> 6000;
            default -> 300;
        };
    }

    static Set<UUID> exemptions(Entity e) {
        return new Exemptions(e);
    }

    /** Paper's live set of collidable exemptions: each change goes to the server. */
    private static final class Exemptions extends AbstractSet<UUID> {
        private final Entity entity;

        Exemptions(Entity entity) {
            this.entity = entity;
        }

        private Set<UUID> kept() {
            return EXEMPTIONS.getOrDefault(entity.getUniqueId(), Set.of());
        }

        private boolean change(int arg, UUID target) {
            if (!On.ON) {
                throw new UnsupportedOperationException("Soulshale: LivingEntity.getCollidableExemptions needs a newer server");
            }
            return VEntityActions.act(entity, COLLIDABLE_EXEMPT, arg, target, null, "LivingEntity.getCollidableExemptions")
                    .get(JAVA_LONG, SsCore.Value.i) != 0;
        }

        @Override
        public int size() {
            return kept().size();
        }

        @Override
        public boolean contains(Object o) {
            return kept().contains(o);
        }

        @Override
        public boolean add(UUID uuid) {
            Objects.requireNonNull(uuid, "uuid");
            boolean changed = change(1, uuid);
            EXEMPTIONS.computeIfAbsent(entity.getUniqueId(), k -> ConcurrentHashMap.newKeySet()).add(uuid);
            return changed;
        }

        @Override
        public boolean remove(Object o) {
            if (!(o instanceof UUID uuid) || !contains(uuid)) {
                return false;
            }
            change(0, uuid);
            kept().remove(uuid);
            return true;
        }

        @Override
        public void clear() {
            if (!isEmpty()) {
                change(2, null);
                EXEMPTIONS.remove(entity.getUniqueId());
            }
        }

        @Override
        public Iterator<UUID> iterator() {
            Iterator<UUID> it = new ArrayList<>(kept()).iterator();
            return new Iterator<>() {
                private UUID last;

                @Override
                public boolean hasNext() {
                    return it.hasNext();
                }

                @Override
                public UUID next() {
                    last = it.next();
                    return last;
                }

                @Override
                public void remove() {
                    Exemptions.this.remove(last);
                }
            };
        }
    }

    /** {@code Mob.setAware}: an unaware mob runs no AI, only physics (saved as Paper saves it). */
    public interface KAware extends Mob {
        @Override
        default boolean isAware() {
            return VEntityPaper.get(this, AWARE, 1) != 0;
        }

        @Override
        default void setAware(boolean aware) {
            VEntityPaper.set(this, AWARE, aware ? 1 : 0, 1, "Mob.setAware");
        }
    }

    /** {@code Explosive.setIsIncendiary}: whether the explosion (a small fireball's hit) sets fire. */
    public interface KIncendiary extends Explosive {
        @Override
        default boolean isIncendiary() {
            double v = VEntityPaper.get(this, INCENDIARY, -1);
            if (v >= 0) {
                return v != 0;
            }
            // Vanilla's choice: no fire from TNT, a ghast's fireball as mobs may grief, a small
            // fireball unless a mob shot it and mobs may not grief.
            if (this instanceof TNTPrimed) {
                return false;
            }
            boolean griefing = !"false".equals(getWorld().getGameRuleValue("mob_griefing"));
            if (this instanceof LargeFireball) {
                return griefing;
            }
            if (this instanceof SmallFireball f) {
                return griefing || !(f.getShooter() instanceof Mob);
            }
            return true;
        }

        @Override
        default void setIsIncendiary(boolean incendiary) {
            VEntityPaper.set(this, INCENDIARY, incendiary ? 1 : 0, -1, "Explosive.setIsIncendiary");
        }
    }
}
