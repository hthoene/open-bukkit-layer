// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.datacomponent.item;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import dev.soulshale.bukkit.VComponents.Banner;
import dev.soulshale.bukkit.VComponents.Dyed;
import dev.soulshale.bukkit.VComponents.Enchants;
import dev.soulshale.bukkit.VComponents.Lore;
import dev.soulshale.bukkit.VComponents.ModelData;
import dev.soulshale.bukkit.VComponents.Potion;
import dev.soulshale.bukkit.VComponents.Profile;
import dev.soulshale.bukkit.VComponents.Rocket;
import dev.soulshale.bukkit.VComponents.Skin;
import dev.soulshale.bukkit.VComponents.Tooltip;
import dev.soulshale.bukkit.VComponents.Trim;
import io.papermc.paper.datacomponent.DataComponentType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.block.banner.Pattern;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

/**
 * The builders of Paper's data component values on Soulshale (found through {@link
 * java.util.ServiceLoader}; in the API's package, as the bridge is not public). The builders it
 * does not have throw; the values are {@link dev.soulshale.bukkit.VComponents}'.
 */
public abstract class SoulshaleItemComponents implements ItemComponentTypesBridge {
    protected SoulshaleItemComponents() {}


    @Override
    public ItemLore.Builder lore() {
        return new ItemLore.Builder() {
            final List<Component> lines = new ArrayList<>();

            @Override
            public ItemLore.Builder lines(List<? extends ComponentLike> l) {
                lines.clear();
                return addLines(l);
            }

            @Override
            public ItemLore.Builder addLine(ComponentLike line) {
                lines.add(line.asComponent());
                return this;
            }

            @Override
            public ItemLore.Builder addLines(List<? extends ComponentLike> l) {
                l.forEach(this::addLine);
                return this;
            }

            @Override
            public ItemLore build() {
                return new Lore(List.copyOf(lines));
            }
        };
    }

    @Override
    public TooltipDisplay.Builder tooltipDisplay() {
        return new TooltipDisplay.Builder() {
            boolean hide;
            final Set<DataComponentType> hidden = new LinkedHashSet<>();

            @Override
            public TooltipDisplay.Builder hideTooltip(boolean hide) {
                this.hide = hide;
                return this;
            }

            @Override
            public TooltipDisplay.Builder addHiddenComponents(DataComponentType... types) {
                hidden.addAll(List.of(types));
                return this;
            }

            @Override
            public TooltipDisplay.Builder hiddenComponents(Set<DataComponentType> types) {
                hidden.clear();
                hidden.addAll(types);
                return this;
            }

            @Override
            public TooltipDisplay build() {
                return new Tooltip(hide, Set.copyOf(hidden));
            }
        };
    }

    @Override
    public CustomModelData.Builder customModelData() {
        return new CustomModelData.Builder() {
            final List<Float> floats = new ArrayList<>();
            final List<Boolean> flags = new ArrayList<>();
            final List<String> strings = new ArrayList<>();
            final List<Color> colors = new ArrayList<>();

            @Override
            public CustomModelData.Builder addFloat(float f) {
                floats.add(f);
                return this;
            }

            @Override
            public CustomModelData.Builder addFloats(List<Float> l) {
                floats.addAll(l);
                return this;
            }

            @Override
            public CustomModelData.Builder addFlag(boolean f) {
                flags.add(f);
                return this;
            }

            @Override
            public CustomModelData.Builder addFlags(List<Boolean> l) {
                flags.addAll(l);
                return this;
            }

            @Override
            public CustomModelData.Builder addString(String s) {
                strings.add(s);
                return this;
            }

            @Override
            public CustomModelData.Builder addStrings(List<String> l) {
                strings.addAll(l);
                return this;
            }

            @Override
            public CustomModelData.Builder addColor(Color c) {
                colors.add(c);
                return this;
            }

            @Override
            public CustomModelData.Builder addColors(List<Color> l) {
                colors.addAll(l);
                return this;
            }

            @Override
            public CustomModelData build() {
                return new ModelData(List.copyOf(floats), List.copyOf(flags), List.copyOf(strings), List.copyOf(colors));
            }
        };
    }

    @Override
    public ItemEnchantments.Builder enchantments() {
        return new ItemEnchantments.Builder() {
            final Map<Enchantment, Integer> levels = new LinkedHashMap<>();

            @Override
            public ItemEnchantments.Builder add(Enchantment e, int level) {
                levels.put(e, level);
                return this;
            }

            @Override
            public ItemEnchantments.Builder addAll(Map<Enchantment, Integer> all) {
                levels.putAll(all);
                return this;
            }

            @Override
            public ItemEnchantments build() {
                return new Enchants(Map.copyOf(levels));
            }
        };
    }

    @Override
    public ResolvableProfile resolvableProfile(PlayerProfile profile) {
        return new Profile(profile.getId(), profile.getName(), List.copyOf(profile.getProperties()));
    }

    @Override
    public ResolvableProfile.Builder resolvableProfile() {
        return new ResolvableProfile.Builder() {
            String name;
            UUID uuid;
            final List<ProfileProperty> props = new ArrayList<>();

            @Override
            public ResolvableProfile.Builder name(String name) {
                this.name = name;
                return this;
            }

            @Override
            public ResolvableProfile.Builder uuid(UUID uuid) {
                this.uuid = uuid;
                return this;
            }

            @Override
            public ResolvableProfile.Builder addProperty(ProfileProperty p) {
                props.add(p);
                return this;
            }

            @Override
            public ResolvableProfile.Builder addProperties(Collection<ProfileProperty> p) {
                props.addAll(p);
                return this;
            }

            @Override
            public ResolvableProfile.Builder skinPatch(ResolvableProfile.SkinPatch patch) {
                return this;
            }

            @Override
            public ResolvableProfile.Builder skinPatch(java.util.function.Consumer<ResolvableProfile.SkinPatchBuilder> patch) {
                return this;
            }

            @Override
            public ResolvableProfile build() {
                return new Profile(uuid, name, List.copyOf(props));
            }
        };
    }

    @Override
    public ResolvableProfile.SkinPatch emptySkinPatch() {
        return new Skin(null, null, null, null);
    }

    @Override
    public DyedItemColor.Builder dyedItemColor() {
        return new DyedItemColor.Builder() {
            Color color = Color.WHITE;

            @Override
            public DyedItemColor.Builder color(Color c) {
                color = c;
                return this;
            }

            @Override
            public DyedItemColor build() {
                return new Dyed(color);
            }
        };
    }

    @Override
    public PotionContents.Builder potionContents() {
        return new PotionContents.Builder() {
            PotionType potion;
            Color color;
            String name;
            final List<PotionEffect> effects = new ArrayList<>();

            @Override
            public PotionContents.Builder potion(PotionType p) {
                potion = p;
                return this;
            }

            @Override
            public PotionContents.Builder customColor(Color c) {
                color = c;
                return this;
            }

            @Override
            public PotionContents.Builder customName(String n) {
                name = n;
                return this;
            }

            @Override
            public PotionContents.Builder addCustomEffect(PotionEffect e) {
                effects.add(e);
                return this;
            }

            @Override
            public PotionContents.Builder addCustomEffects(List<PotionEffect> l) {
                effects.addAll(l);
                return this;
            }

            @Override
            public PotionContents build() {
                return new Potion(potion, color, List.copyOf(effects), name);
            }
        };
    }

    @Override
    public Fireworks.Builder fireworks() {
        return new Fireworks.Builder() {
            int duration;
            final List<FireworkEffect> effects = new ArrayList<>();

            @Override
            public Fireworks.Builder flightDuration(int d) {
                duration = d;
                return this;
            }

            @Override
            public Fireworks.Builder addEffect(FireworkEffect e) {
                effects.add(e);
                return this;
            }

            @Override
            public Fireworks.Builder addEffects(List<FireworkEffect> l) {
                effects.addAll(l);
                return this;
            }

            @Override
            public Fireworks build() {
                return new Rocket(List.copyOf(effects), duration);
            }
        };
    }

    @Override
    public BannerPatternLayers.Builder bannerPatternLayers() {
        return new BannerPatternLayers.Builder() {
            final List<Pattern> patterns = new ArrayList<>();

            @Override
            public BannerPatternLayers.Builder add(Pattern p) {
                patterns.add(p);
                return this;
            }

            @Override
            public BannerPatternLayers.Builder addAll(List<Pattern> l) {
                patterns.addAll(l);
                return this;
            }

            @Override
            public BannerPatternLayers build() {
                return new Banner(List.copyOf(patterns));
            }
        };
    }

    @Override
    public ItemArmorTrim.Builder itemArmorTrim(ArmorTrim trim) {
        return new ItemArmorTrim.Builder() {
            ArmorTrim value = trim;

            @Override
            public ItemArmorTrim.Builder armorTrim(ArmorTrim t) {
                value = t;
                return this;
            }

            @Override
            public ItemArmorTrim build() {
                return new Trim(value);
            }
        };
    }
}
