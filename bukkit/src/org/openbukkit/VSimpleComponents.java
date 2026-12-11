// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import static org.openbukkit.VUseComponents.*;

import io.papermc.paper.block.BlockPredicate;
import io.papermc.paper.datacomponent.item.BlockItemDataProperties;
import io.papermc.paper.datacomponent.item.ItemAdventurePredicate;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import io.papermc.paper.datacomponent.item.JukeboxPlayable;
import io.papermc.paper.datacomponent.item.MapDecorations;
import io.papermc.paper.datacomponent.item.MapId;
import io.papermc.paper.datacomponent.item.OminousBottleAmplifier;
import io.papermc.paper.datacomponent.item.SignText;
import io.papermc.paper.datacomponent.item.SulfurCubeContent;
import io.papermc.paper.datacomponent.item.SuspiciousStewEffects;
import io.papermc.paper.datacomponent.item.UseRemainder;
import io.papermc.paper.datacomponent.item.attribute.AttributeModifierDisplay;
import io.papermc.paper.potion.SuspiciousEffectEntry;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.DyeColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.map.MapCursor;
import org.bukkit.potion.PotionEffectType;

/** The single-value item components of {@link VUseComponents} (map ids, remainders, songs, signs, decorations, attribute modifier displays and more) read from and written to NBT. */
final class VSimpleComponents {
    private VSimpleComponents() {}

    static Object readSimple(Class<?> c, Object v) {
        if (c == MapId.class) {
            return new MapIdValue(integer(v, 0));
        }
        if (c == OminousBottleAmplifier.class) {
            return new Amplifier(integer(v, 0));
        }
        if (c == UseRemainder.class) {
            return new Remainder(VItemStack.fromSnbt(Snbt.write(map(v))));
        }
        if (c == SulfurCubeContent.class) {
            return new SulfurCube(VItemStack.fromSnbt(Snbt.write(map(v))));
        }
        if (c == JukeboxPlayable.class) {
            return new Jukebox(registered(Registry.JUKEBOX_SONG, v instanceof Map<?, ?> m ? m.get("song") : v));
        }
        if (c == SignText.class) {
            Map<?, ?> m = map(v);
            List<Component> lines = new ArrayList<>();
            list(m.get("messages")).forEach(x -> lines.add(VItemMeta.text(x)));
            while (lines.size() < 4) {
                lines.add(Component.empty());
            }
            DyeColor color = m.get("color") == null
                    ? DyeColor.BLACK
                    : DyeColor.valueOf(String.valueOf(m.get("color")).toUpperCase(Locale.ROOT));
            return new Sign(List.copyOf(lines), color, flag(m.get("has_glowing_text"), false));
        }
        if (c == ItemAdventurePredicate.class) {
            List<BlockPredicate> predicates = new ArrayList<>();
            oneOrList(v).forEach(x -> {
                Object blocks = map(x).get("blocks");
                predicates.add(BlockPredicate.predicate()
                        .blocks(blocks == null ? null : keySet(blocks, RegistryKey.BLOCK))
                        .build());
            });
            return new Adventure(List.copyOf(predicates));
        }
        if (c == SuspiciousStewEffects.class) {
            List<SuspiciousEffectEntry> effects = new ArrayList<>();
            list(v).forEach(x -> {
                Map<?, ?> e = map(x);
                PotionEffectType type = registered(Registry.MOB_EFFECT, e.get("id"));
                if (type != null) {
                    effects.add(SuspiciousEffectEntry.create(type, integer(e.get("duration"), 160)));
                }
            });
            return new Stew(List.copyOf(effects));
        }
        if (c == MapDecorations.class) {
            Map<String, MapDecorations.DecorationEntry> out = new LinkedHashMap<>();
            map(v).forEach((k, x) -> {
                Map<?, ?> e = map(x);
                MapCursor.Type type = registered(Registry.MAP_DECORATION_TYPE, e.get("type"));
                if (type != null) {
                    out.put(
                            String.valueOf(k),
                            new Decoration(
                                    type, number(e.get("x"), 0), number(e.get("z"), 0), number(e.get("rotation"), 0)));
                }
            });
            return new Decorations(java.util.Collections.unmodifiableMap(out));
        }
        if (c == ItemAttributeModifiers.class) {
            return modifiers(v);
        }
        if (c == BlockItemDataProperties.class) {
            Map<String, String> props = new LinkedHashMap<>();
            map(v).forEach((k, x) -> props.put(String.valueOf(k), String.valueOf(x)));
            return new BlockStateValue(java.util.Collections.unmodifiableMap(props));
        }
        return null;
    }

    private static Modifiers modifiers(Object v) {
        Object l = v instanceof Map<?, ?> m ? m.get("modifiers") : v;
        List<ItemAttributeModifiers.Entry> out = new ArrayList<>();
        for (Object x : list(l)) {
            Map<?, ?> e = map(x);
            Attribute attribute = registered(Registry.ATTRIBUTE, e.get("type"));
            NamespacedKey id = NamespacedKey.fromString(String.valueOf(e.get("id")));
            if (attribute == null || id == null) {
                continue;
            }
            EquipmentSlotGroup slot =
                    e.get("slot") == null ? null : EquipmentSlotGroup.getByName(String.valueOf(e.get("slot")));
            AttributeModifier modifier = new AttributeModifier(
                    id,
                    e.get("amount") instanceof Number n ? n.doubleValue() : 0,
                    VItemMetaReading.operation(e.get("operation")),
                    slot == null ? EquipmentSlotGroup.ANY : slot);
            out.add(new ModifierEntry(attribute, modifier, display(e.get("display"))));
        }
        return new Modifiers(List.copyOf(out));
    }

    private static AttributeModifierDisplay display(Object v) {
        Map<?, ?> d = map(v);
        return switch (String.valueOf(d.get("type"))) {
            case "hidden" -> Display.HIDDEN;
            case "override" -> new OverrideDisplay(VItemMeta.text(d.get("value")));
            default -> Display.DEFAULT;
        };
    }

    static Object writeSimple(Object value) {
        return switch (value) {
            case MapId id -> id.id();
            case OminousBottleAmplifier a -> a.amplifier();
            case UseRemainder r -> VTileState.itemNbt(r.transformInto());
            case SulfurCubeContent s -> VTileState.itemNbt(s.absorbedItem());
            case JukeboxPlayable j -> j.jukeboxSong().getKey().toString();
            case SignText s -> {
                Map<String, Object> m = new LinkedHashMap<>();
                List<Object> lines = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    lines.add(
                            VItemMeta.snbtText(i < s.lines().size() ? s.lines().get(i) : Component.empty()));
                }
                m.put("messages", lines);
                m.put("color", s.color().name().toLowerCase(Locale.ROOT));
                m.put("has_glowing_text", s.hasGlowingText());
                yield m;
            }
            case ItemAdventurePredicate a -> {
                List<Object> l = new ArrayList<>();
                for (BlockPredicate p : a.predicates()) {
                    Map<String, Object> x = new LinkedHashMap<>();
                    if (p.blocks() != null) {
                        x.put("blocks", keySetNbt(p.blocks()));
                    }
                    l.add(x);
                }
                yield l;
            }
            case SuspiciousStewEffects s -> {
                List<Object> l = new ArrayList<>();
                for (SuspiciousEffectEntry e : s.effects()) {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("id", e.effect().getKey().toString());
                    x.put("duration", e.duration());
                    l.add(x);
                }
                yield l;
            }
            case MapDecorations d -> {
                Map<String, Object> m = new LinkedHashMap<>();
                d.decorations().forEach((k, e) -> {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("type", e.type().getKey().toString());
                    x.put("x", e.x());
                    x.put("z", e.z());
                    x.put("rotation", e.rotation());
                    m.put(k, x);
                });
                yield m;
            }
            case ItemAttributeModifiers a -> {
                List<Object> l = new ArrayList<>();
                for (ItemAttributeModifiers.Entry e : a.modifiers()) {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("type", e.attribute().getKey().toString());
                    x.put("id", e.modifier().getKey().toString());
                    x.put("amount", e.modifier().getAmount());
                    x.put("operation", VItemMetaReading.operation(e.modifier().getOperation()));
                    x.put("slot", e.modifier().getSlotGroup().toString());
                    if (!(e.display() instanceof AttributeModifierDisplay.Default)) {
                        x.put("display", displayNbt(e.display()));
                    }
                    l.add(x);
                }
                yield l;
            }
            case BlockStateValue s -> new LinkedHashMap<String, Object>(s.properties());
            default -> null;
        };
    }

    private static Map<String, Object> displayNbt(AttributeModifierDisplay d) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (d instanceof AttributeModifierDisplay.OverrideText o) {
            m.put("type", "override");
            m.put("value", VItemMeta.snbtText(o.text()));
        } else {
            m.put("type", d instanceof AttributeModifierDisplay.Hidden ? "hidden" : "default");
        }
        return m;
    }
}
