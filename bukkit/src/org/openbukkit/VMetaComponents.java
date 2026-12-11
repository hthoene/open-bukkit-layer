// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.JukeboxSong;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.components.FoodComponent;
import org.bukkit.inventory.meta.components.JukeboxPlayableComponent;
import org.bukkit.inventory.meta.components.ToolComponent;
import org.bukkit.inventory.meta.components.UseCooldownComponent;

/**
 * Bukkit's views of item components ({@code ItemMeta.getTool()}, {@code getFood()}, ...): each
 * holds the component as Vanilla's data (parsed SNBT, the codec's field names) and is written
 * back into the item's components by {@code ItemMeta.setTool(...)}.
 */
final class VMetaComponents {
    private VMetaComponents() {}

    static boolean bool(Object v, boolean fallback) {
        return v instanceof Boolean b ? b : v instanceof Number n ? n.intValue() != 0 : fallback;
    }

    static float number(Object v, float fallback) {
        return v instanceof Number n ? n.floatValue() : fallback;
    }

    static Map<String, Object> copy(Object component) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (component instanceof Map<?, ?> source) {
            source.forEach((k, v) -> m.put(k.toString(), v));
        }
        return m;
    }

    /** A holder set of a registry ({@code "id"}, {@code ["id", ...]} or {@code "#tag"}) as the keys it names. */
    static <T extends Keyed> List<T> holders(Object set, Registry<T> registry, Class<T> type, String tagRegistry) {
        List<T> out = new ArrayList<>();
        if (set instanceof String s && s.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(s.substring(1));
            Tag<T> tag = key == null ? null : org.bukkit.Bukkit.getTag(tagRegistry, key, type);
            if (tag != null) {
                out.addAll(tag.getValues());
            }
        } else if (set instanceof String s) {
            add(out, registry, s);
        } else if (set instanceof List<?> l) {
            l.forEach(x -> add(out, registry, String.valueOf(x)));
        }
        return out;
    }

    private static <T extends Keyed> void add(List<T> out, Registry<T> registry, String id) {
        NamespacedKey key = NamespacedKey.fromString(id);
        T value = key == null ? null : registry.get(key);
        if (value != null) {
            out.add(value);
        }
    }

    static Object keys(Collection<? extends Keyed> values) {
        List<Object> ids = new ArrayList<>();
        values.forEach(v -> ids.add(v.getKey().toString()));
        return ids.size() == 1 ? ids.getFirst() : ids;
    }

    static Sound sound(Object v, Sound fallback) {
        Object id = v instanceof Map<?, ?> m ? m.get("sound_id") : v;
        NamespacedKey key = id instanceof String s ? NamespacedKey.fromString(s) : null;
        Sound sound = key == null ? null : Registry.SOUNDS.get(key);
        return sound == null ? fallback : sound;
    }

    /** {@code minecraft:tool}. */
    static final class Tool implements ToolComponent {
        final Map<String, Object> data;

        Tool(Object component) {
            data = copy(component);
            if (!(data.get("rules") instanceof List<?>)) {
                data.put("rules", new ArrayList<>());
            }
        }

        @SuppressWarnings("unchecked")
        private List<Object> rules() {
            if (!(data.get("rules") instanceof ArrayList<?>)) {
                data.put("rules", new ArrayList<>((List<Object>) data.get("rules")));
            }
            return (List<Object>) data.get("rules");
        }

        @Override
        public float getDefaultMiningSpeed() {
            return number(data.get("default_mining_speed"), 1.0F);
        }

        @Override
        public void setDefaultMiningSpeed(float speed) {
            data.put("default_mining_speed", speed);
        }

        @Override
        public int getDamagePerBlock() {
            return (int) number(data.get("damage_per_block"), 1);
        }

        @Override
        public void setDamagePerBlock(int damage) {
            if (damage < 0) {
                throw new IllegalArgumentException("damage must be non-negative");
            }
            data.put("damage_per_block", damage);
        }

        @Override
        public List<ToolRule> getRules() {
            List<ToolRule> out = new ArrayList<>();
            for (Object r : rules()) {
                out.add(new Rule(copy(r)));
            }
            return out;
        }

        @Override
        public void setRules(List<ToolRule> rules) {
            List<Object> list = rules();
            list.clear();
            for (ToolRule r : rules) {
                list.add(Rule.of(r).data);
            }
        }

        private ToolRule add(Object blocks, Float speed, Boolean correct) {
            Rule rule = new Rule(new LinkedHashMap<>());
            rule.data.put("blocks", blocks);
            rule.setSpeed(speed);
            rule.setCorrectForDrops(correct);
            rules().add(rule.data);
            return rule;
        }

        @Override
        public ToolRule addRule(Material block, Float speed, Boolean correctForDrops) {
            return add(block.getKey().toString(), speed, correctForDrops);
        }

        @Override
        public ToolRule addRule(Collection<Material> blocks, Float speed, Boolean correctForDrops) {
            return add(keys(blocks), speed, correctForDrops);
        }

        @Override
        public ToolRule addRule(Tag<Material> tag, Float speed, Boolean correctForDrops) {
            return add("#" + tag.getKey(), speed, correctForDrops);
        }

        @Override
        public boolean removeRule(ToolRule rule) {
            return rules().remove(Rule.of(rule).data);
        }

        @Override
        public Map<String, Object> serialize() {
            return Map.of("snbt", Snbt.write(data));
        }

        /** One rule of a tool. */
        static final class Rule implements ToolRule {
            final Map<String, Object> data;

            Rule(Map<String, Object> data) {
                this.data = data;
            }

            static Rule of(ToolRule r) {
                if (r instanceof Rule own) {
                    return own;
                }
                Rule rule = new Rule(new LinkedHashMap<>());
                rule.setBlocks(r.getBlocks());
                rule.setSpeed(r.getSpeed());
                rule.setCorrectForDrops(r.isCorrectForDrops());
                return rule;
            }

            @Override
            public Collection<Material> getBlocks() {
                return holders(data.get("blocks"), Registry.MATERIAL, Material.class, Tag.REGISTRY_BLOCKS);
            }

            @Override
            public void setBlocks(Material block) {
                data.put("blocks", block.getKey().toString());
            }

            @Override
            public void setBlocks(Collection<Material> blocks) {
                data.put("blocks", keys(blocks));
            }

            @Override
            public void setBlocks(Tag<Material> tag) {
                data.put("blocks", "#" + tag.getKey());
            }

            @Override
            public Float getSpeed() {
                return data.get("speed") instanceof Number n ? n.floatValue() : null;
            }

            @Override
            public void setSpeed(Float speed) {
                if (speed == null) {
                    data.remove("speed");
                } else {
                    data.put("speed", speed);
                }
            }

            @Override
            public Boolean isCorrectForDrops() {
                return data.containsKey("correct_for_drops") ? bool(data.get("correct_for_drops"), false) : null;
            }

            @Override
            public void setCorrectForDrops(Boolean correct) {
                if (correct == null) {
                    data.remove("correct_for_drops");
                } else {
                    data.put("correct_for_drops", correct);
                }
            }

            @Override
            public Map<String, Object> serialize() {
                return Map.of("snbt", Snbt.write(data));
            }

            @Override
            public boolean equals(Object o) {
                return o instanceof Rule r && r.data.equals(data);
            }

            @Override
            public int hashCode() {
                return data.hashCode();
            }
        }
    }

    /** {@code minecraft:food}. */
    static final class Food implements FoodComponent {
        final Map<String, Object> data;

        Food(Object component) {
            data = copy(component);
            data.putIfAbsent("nutrition", 0);
            data.putIfAbsent("saturation", 0.0F);
        }

        @Override
        public int getNutrition() {
            return (int) number(data.get("nutrition"), 0);
        }

        @Override
        public void setNutrition(int nutrition) {
            if (nutrition < 0) {
                throw new IllegalArgumentException("nutrition must be non-negative");
            }
            data.put("nutrition", nutrition);
        }

        @Override
        public float getSaturation() {
            return number(data.get("saturation"), 0);
        }

        @Override
        public void setSaturation(float saturation) {
            data.put("saturation", saturation);
        }

        @Override
        public boolean canAlwaysEat() {
            return bool(data.get("can_always_eat"), false);
        }

        @Override
        public void setCanAlwaysEat(boolean canAlwaysEat) {
            data.put("can_always_eat", canAlwaysEat);
        }

        @Override
        public Map<String, Object> serialize() {
            return Map.of("snbt", Snbt.write(data));
        }
    }

    /** {@code minecraft:use_cooldown}. */
    static final class UseCooldown implements UseCooldownComponent {
        final Map<String, Object> data;

        UseCooldown(Object component) {
            data = copy(component);
            data.putIfAbsent("seconds", 1.0F);
        }

        @Override
        public float getCooldownSeconds() {
            return number(data.get("seconds"), 1.0F);
        }

        @Override
        public void setCooldownSeconds(float seconds) {
            if (!(seconds > 0)) {
                throw new IllegalArgumentException("seconds must be positive");
            }
            data.put("seconds", seconds);
        }

        @Override
        public NamespacedKey getCooldownGroup() {
            return data.get("cooldown_group") instanceof String s ? NamespacedKey.fromString(s) : null;
        }

        @Override
        public void setCooldownGroup(NamespacedKey group) {
            if (group == null) {
                data.remove("cooldown_group");
            } else {
                data.put("cooldown_group", group.toString());
            }
        }

        @Override
        public Map<String, Object> serialize() {
            return Map.of("snbt", Snbt.write(data));
        }
    }

    /** {@code minecraft:equippable}. */
    static final class Equippable implements EquippableComponent {
        final Map<String, Object> data;

        Equippable(Object component) {
            data = copy(component);
            data.putIfAbsent("slot", "head");
        }

        private void key(String field, NamespacedKey key) {
            if (key == null) {
                data.remove(field);
            } else {
                data.put(field, key.toString());
            }
        }

        private NamespacedKey key(String field) {
            return data.get(field) instanceof String s ? NamespacedKey.fromString(s) : null;
        }

        @Override
        public EquipmentSlot getSlot() {
            return switch (String.valueOf(data.get("slot"))) {
                case "mainhand" -> EquipmentSlot.HAND;
                case "offhand" -> EquipmentSlot.OFF_HAND;
                case "feet" -> EquipmentSlot.FEET;
                case "legs" -> EquipmentSlot.LEGS;
                case "chest" -> EquipmentSlot.CHEST;
                case "body" -> EquipmentSlot.BODY;
                case "saddle" -> EquipmentSlot.SADDLE;
                default -> EquipmentSlot.HEAD;
            };
        }

        @Override
        public void setSlot(EquipmentSlot slot) {
            data.put(
                    "slot",
                    switch (slot) {
                        case HAND -> "mainhand";
                        case OFF_HAND -> "offhand";
                        default -> slot.name().toLowerCase(Locale.ROOT);
                    });
        }

        @Override
        public Sound getEquipSound() {
            return sound(data.get("equip_sound"), Sound.ITEM_ARMOR_EQUIP_GENERIC);
        }

        @Override
        public void setEquipSound(Sound sound) {
            if (sound == null) {
                data.remove("equip_sound");
            } else {
                data.put("equip_sound", Registry.SOUNDS.getKeyOrThrow(sound).toString());
            }
        }

        @Override
        public NamespacedKey getModel() {
            return key("asset_id");
        }

        @Override
        public void setModel(NamespacedKey key) {
            key("asset_id", key);
        }

        @Override
        public NamespacedKey getCameraOverlay() {
            return key("camera_overlay");
        }

        @Override
        public void setCameraOverlay(NamespacedKey key) {
            key("camera_overlay", key);
        }

        @Override
        public Collection<EntityType> getAllowedEntities() {
            return data.containsKey("allowed_entities")
                    ? holders(
                            data.get("allowed_entities"),
                            Registry.ENTITY_TYPE,
                            EntityType.class,
                            Tag.REGISTRY_ENTITY_TYPES)
                    : null;
        }

        @Override
        public void setAllowedEntities(EntityType type) {
            if (type == null) {
                data.remove("allowed_entities");
            } else {
                data.put("allowed_entities", type.getKey().toString());
            }
        }

        @Override
        public void setAllowedEntities(Collection<EntityType> types) {
            if (types == null) {
                data.remove("allowed_entities");
            } else {
                data.put("allowed_entities", keys(types));
            }
        }

        @Override
        public void setAllowedEntities(Tag<EntityType> tag) {
            if (tag == null) {
                data.remove("allowed_entities");
            } else {
                data.put("allowed_entities", "#" + tag.getKey());
            }
        }

        @Override
        public boolean isDispensable() {
            return bool(data.get("dispensable"), true);
        }

        @Override
        public void setDispensable(boolean value) {
            data.put("dispensable", value);
        }

        @Override
        public boolean isSwappable() {
            return bool(data.get("swappable"), true);
        }

        @Override
        public void setSwappable(boolean value) {
            data.put("swappable", value);
        }

        @Override
        public boolean isDamageOnHurt() {
            return bool(data.get("damage_on_hurt"), true);
        }

        @Override
        public void setDamageOnHurt(boolean value) {
            data.put("damage_on_hurt", value);
        }

        @Override
        public boolean isEquipOnInteract() {
            return bool(data.get("equip_on_interact"), false);
        }

        @Override
        public void setEquipOnInteract(boolean value) {
            data.put("equip_on_interact", value);
        }

        @Override
        public boolean canBeSheared() {
            return bool(data.get("can_be_sheared"), false);
        }

        @Override
        public void setCanBeSheared(boolean value) {
            data.put("can_be_sheared", value);
        }

        @Override
        public Sound getShearingSound() {
            return sound(data.get("shearing_sound"), Sound.ITEM_SHEARS_SNIP);
        }

        @Override
        public void setShearingSound(Sound sound) {
            if (sound == null) {
                data.remove("shearing_sound");
            } else {
                data.put("shearing_sound", Registry.SOUNDS.getKeyOrThrow(sound).toString());
            }
        }

        @Override
        public Map<String, Object> serialize() {
            return Map.of("snbt", Snbt.write(data));
        }
    }

    /** {@code minecraft:jukebox_playable}: the song's id. */
    static final class JukeboxPlayable implements JukeboxPlayableComponent {
        String song;

        JukeboxPlayable(Object component) {
            song = component instanceof String s ? s : "minecraft:13";
        }

        @Override
        public JukeboxSong getSong() {
            NamespacedKey key = getSongKey();
            return key == null ? null : Registry.JUKEBOX_SONG.get(key);
        }

        @Override
        public NamespacedKey getSongKey() {
            return NamespacedKey.fromString(song);
        }

        @Override
        public void setSong(JukeboxSong value) {
            song = value.getKey().toString();
        }

        @Override
        public void setSongKey(NamespacedKey key) {
            song = key.toString();
        }

        @Override
        public Map<String, Object> serialize() {
            return Map.of("song", song);
        }
    }
}
