// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.FireworkEffect;
import org.bukkit.inventory.meta.FireworkMeta;

/** A firework rocket's meta: the {@code minecraft:fireworks} component. */
public abstract class VFireworkMeta extends VItemMeta implements FireworkMeta {
    private static final String FIREWORKS = "minecraft:fireworks";

    protected VFireworkMeta() {}

    private VComponents.Rocket rocket() {
        Object v = unhandledTags.get(FIREWORKS);
        return v == null ? new VComponents.Rocket(List.of(), 0) : (VComponents.Rocket) VComponents.read(FIREWORKS, v);
    }

    private void rocket(List<FireworkEffect> effects, int power) {
        if (effects.isEmpty() && power == 0) {
            unhandledTags.remove(FIREWORKS);
        } else {
            unhandledTags.put(
                    FIREWORKS, VComponents.write(FIREWORKS, new VComponents.Rocket(List.copyOf(effects), power)));
        }
    }

    @Override
    public void addEffect(FireworkEffect effect) {
        addEffects(List.of(effect));
    }

    @Override
    public void addEffects(FireworkEffect... effects) {
        addEffects(List.of(effects));
    }

    @Override
    public void addEffects(Iterable<FireworkEffect> effects) {
        VComponents.Rocket r = rocket();
        List<FireworkEffect> all = new ArrayList<>(r.effects());
        effects.forEach(all::add);
        rocket(all, r.flightDuration());
    }

    @Override
    public List<FireworkEffect> getEffects() {
        return rocket().effects();
    }

    @Override
    public int getEffectsSize() {
        return rocket().effects().size();
    }

    @Override
    public void removeEffect(int index) {
        VComponents.Rocket r = rocket();
        List<FireworkEffect> all = new ArrayList<>(r.effects());
        all.remove(index);
        rocket(all, r.flightDuration());
    }

    @Override
    public void clearEffects() {
        rocket(List.of(), rocket().flightDuration());
    }

    @Override
    public boolean hasEffects() {
        return !rocket().effects().isEmpty();
    }

    @Override
    public boolean hasPower() {
        return unhandledTags.get(FIREWORKS) instanceof Map<?, ?> m && m.containsKey("flight_duration");
    }

    @Override
    public int getPower() {
        return rocket().flightDuration();
    }

    @Override
    public void setPower(int power) {
        if (power < 0 || power > 255) {
            throw new IllegalArgumentException("Power cannot be less than 0 or greater than 255: " + power);
        }
        rocket(rocket().effects(), power);
    }

    @Override
    public VFireworkMeta clone() {
        return (VFireworkMeta) super.clone();
    }
}
