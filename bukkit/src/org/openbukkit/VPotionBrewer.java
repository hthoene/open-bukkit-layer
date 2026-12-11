// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.Collection;
import java.util.List;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * {@link org.bukkit.Server#getPotionBrewer}: the effects of potion types. The server brews only
 * Vanilla's mixes; plugin mixes are not there yet.
 */
final class VPotionBrewer implements org.bukkit.potion.PotionBrewer {
    static final VPotionBrewer INSTANCE = new VPotionBrewer();

    private VPotionBrewer() {}

    @Override
    public void addPotionMix(io.papermc.paper.potion.PotionMix mix) {
        throw new UnsupportedOperationException("Open Bukkit Layer: PotionBrewer.addPotionMix is not implemented yet");
    }

    @Override
    public void removePotionMix(org.bukkit.NamespacedKey key) {
        throw new UnsupportedOperationException(
                "Open Bukkit Layer: PotionBrewer.removePotionMix is not implemented yet");
    }

    /** No plugin mixes are ever added, so Vanilla's are all there is. */
    @Override
    public void resetPotionMixes() {}

    @Override
    public PotionEffect createEffect(PotionEffectType type, int duration, int amplifier) {
        return new PotionEffect(type, type.isInstant() ? 1 : duration, amplifier);
    }

    @Override
    public Collection<PotionEffect> getEffects(PotionType type, boolean upgraded, boolean extended) {
        PotionType variant = upgraded ? variant(type, "STRONG_") : extended ? variant(type, "LONG_") : type;
        return List.copyOf(variant.getPotionEffects());
    }

    private static PotionType variant(PotionType type, String prefix) {
        try {
            return PotionType.valueOf(prefix + type.name());
        } catch (IllegalArgumentException e) {
            return type;
        }
    }
}
