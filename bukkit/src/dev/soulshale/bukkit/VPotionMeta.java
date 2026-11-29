// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/** A potion's (or tipped arrow's) meta: the {@code minecraft:potion_contents} component. */
public abstract class VPotionMeta extends VItemMeta implements PotionMeta {
    private static final String CONTENTS = "minecraft:potion_contents";

    protected VPotionMeta() {}

    private VComponents.Potion contents() {
        Object v = unhandledTags.get(CONTENTS);
        return v == null ? new VComponents.Potion(null, null, List.of(), null) : VComponents.potion(v);
    }

    private void contents(PotionType potion, Color color, List<PotionEffect> effects, String name) {
        VComponents.Potion p = new VComponents.Potion(potion, color, List.copyOf(effects), name);
        if (potion == null && color == null && effects.isEmpty() && name == null) {
            unhandledTags.remove(CONTENTS);
        } else {
            unhandledTags.put(CONTENTS, VComponents.potion(p));
        }
    }

    @Override
    public void setBasePotionType(PotionType type) {
        VComponents.Potion p = contents();
        contents(type, p.customColor(), p.customEffects(), p.customName());
    }

    @Override
    public PotionType getBasePotionType() {
        return contents().potion();
    }

    @Override
    public boolean hasBasePotionType() {
        return contents().potion() != null;
    }

    @Override
    public boolean hasCustomEffects() {
        return !contents().customEffects().isEmpty();
    }

    @Override
    public List<PotionEffect> getCustomEffects() {
        return contents().customEffects();
    }

    @Override
    public List<PotionEffect> getAllEffects() {
        return contents().allEffects();
    }

    @Override
    public boolean addCustomEffect(PotionEffect effect, boolean overwrite) {
        VComponents.Potion p = contents();
        List<PotionEffect> effects = new ArrayList<>(p.customEffects());
        for (int i = 0; i < effects.size(); i++) {
            if (effects.get(i).getType().equals(effect.getType())) {
                if (!overwrite) {
                    return false;
                }
                effects.set(i, effect);
                contents(p.potion(), p.customColor(), effects, p.customName());
                return true;
            }
        }
        effects.add(effect);
        contents(p.potion(), p.customColor(), effects, p.customName());
        return true;
    }

    @Override
    public boolean removeCustomEffect(PotionEffectType type) {
        VComponents.Potion p = contents();
        List<PotionEffect> effects = new ArrayList<>(p.customEffects());
        boolean removed = effects.removeIf(e -> e.getType().equals(type));
        contents(p.potion(), p.customColor(), effects, p.customName());
        return removed;
    }

    @Override
    public boolean hasCustomEffect(PotionEffectType type) {
        return contents().customEffects().stream().anyMatch(e -> e.getType().equals(type));
    }

    @Override
    public boolean setMainEffect(PotionEffectType type) {
        VComponents.Potion p = contents();
        List<PotionEffect> effects = new ArrayList<>(p.customEffects());
        for (int i = 0; i < effects.size(); i++) {
            if (effects.get(i).getType().equals(type)) {
                effects.addFirst(effects.remove(i));
                contents(p.potion(), p.customColor(), effects, p.customName());
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean clearCustomEffects() {
        VComponents.Potion p = contents();
        boolean had = !p.customEffects().isEmpty();
        contents(p.potion(), p.customColor(), List.of(), p.customName());
        return had;
    }

    @Override
    public boolean hasColor() {
        return contents().customColor() != null;
    }

    @Override
    public Color getColor() {
        return contents().customColor();
    }

    @Override
    public void setColor(Color color) {
        VComponents.Potion p = contents();
        contents(p.potion(), color, p.customEffects(), p.customName());
    }

    @Override
    public Color computeEffectiveColor() {
        return contents().computeEffectiveColor();
    }

    @Override
    public boolean hasCustomPotionName() {
        return contents().customName() != null;
    }

    @Override
    public String getCustomPotionName() {
        return contents().customName();
    }

    @Override
    public void setCustomPotionName(String name) {
        VComponents.Potion p = contents();
        contents(p.potion(), p.customColor(), p.customEffects(), name);
    }

    @Override
    public VPotionMeta clone() {
        return (VPotionMeta) super.clone();
    }
}
