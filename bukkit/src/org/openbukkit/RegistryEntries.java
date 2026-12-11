// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry;
import io.papermc.paper.registry.set.RegistryKeySet;
import io.papermc.paper.registry.set.RegistrySet;
import io.papermc.paper.registry.tag.Tag;
import io.papermc.paper.registry.tag.TagKey;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Keyed;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemType;

/**
 * Builders of registry entries that plugins compose in bootstrap events, kept as the entry's data
 * pack JSON (fields the API has no setter for, such as an enchantment's effects, stay as read).
 */
final class RegistryEntries {
    private RegistryEntries() {}

    /** A builder of one entry: its JSON. */
    interface Builder {
        /** Starts from an entry's JSON (copyFrom). */
        void load(JsonObject json);

        /** The entry's JSON. */
        JsonObject json();
    }

    /** The builder of a registry's entries; null for a registry the layer cannot add to. */
    static Builder builder(RegistryKey<?> registry) {
        if (registry == RegistryKey.ENCHANTMENT) {
            return new EnchantmentBuilder();
        }
        RegistryEntries.Builder builder = RegistryBuilders.of(registry);
        return builder != null ? builder : RegistryBuilders2.of(registry);
    }

    /** A key set as JSON: {@code #tag}, one id, or a list of ids. */
    static JsonElement keySet(RegistryKeySet<?> set) {
        if (set instanceof Tag<?> t) {
            return new com.google.gson.JsonPrimitive("#" + t.tagKey().key().asString());
        }
        JsonArray a = new JsonArray();
        for (TypedKey<?> k : set.values()) {
            a.add(k.key().asString());
        }
        return a.size() == 1 ? a.get(0) : a;
    }

    /** A key set of JSON (as {@link #keySet(RegistryKeySet)} writes it); null for none. */
    static <T extends Keyed> RegistryKeySet<T> keySet(RegistryKey<T> registry, JsonElement json) {
        if (json == null || json.isJsonNull()) {
            return null;
        }
        if (json.isJsonPrimitive() && json.getAsString().startsWith("#")) {
            return new BootstrapEvents.TagRef<>(
                    TagKey.create(registry, Key.key(json.getAsString().substring(1))));
        }
        List<TypedKey<T>> keys = new ArrayList<>();
        if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                keys.add(TypedKey.create(registry, Key.key(e.getAsString())));
            }
        } else {
            keys.add(TypedKey.create(registry, Key.key(json.getAsString())));
        }
        return RegistrySet.keySet(registry, keys);
    }

    /** Paper's {@code EnchantmentRegistryEntry.Builder} as an enchantment's JSON. */
    static final class EnchantmentBuilder implements Builder, EnchantmentRegistryEntry.Builder {
        private JsonObject json = defaults();

        private static JsonObject defaults() {
            JsonObject o = new JsonObject();
            o.add("effects", new JsonObject());
            o.add("slots", new JsonArray());
            o.add("supported_items", new JsonArray());
            o.addProperty("weight", 1);
            o.addProperty("max_level", 1);
            o.addProperty("anvil_cost", 1);
            return o;
        }

        @Override
        public void load(JsonObject from) {
            json = from.deepCopy();
        }

        @Override
        public JsonObject json() {
            return json;
        }

        private static JsonObject cost(EnchantmentCost cost) {
            JsonObject o = new JsonObject();
            o.addProperty("base", cost.baseCost());
            o.addProperty("per_level_above_first", cost.additionalPerLevelCost());
            return o;
        }

        private EnchantmentCost cost(String field) {
            if (json.get(field) instanceof JsonObject o) {
                return EnchantmentCost.of(
                        o.has("base") ? o.get("base").getAsInt() : 0,
                        o.has("per_level_above_first")
                                ? o.get("per_level_above_first").getAsInt()
                                : 0);
            }
            return EnchantmentCost.of(0, 0);
        }

        private int integer(String field) {
            return json.has(field) ? json.get(field).getAsInt() : 0;
        }

        @Override
        public Component description() {
            return json.has("description")
                    ? GsonComponentSerializer.gson().deserializeFromTree(json.get("description"))
                    : Component.empty();
        }

        @Override
        public RegistryKeySet<ItemType> supportedItems() {
            return keySet(RegistryKey.ITEM, json.get("supported_items"));
        }

        @Override
        public RegistryKeySet<ItemType> primaryItems() {
            return keySet(RegistryKey.ITEM, json.get("primary_items"));
        }

        @Override
        public int weight() {
            return integer("weight");
        }

        @Override
        public int maxLevel() {
            return integer("max_level");
        }

        @Override
        public EnchantmentCost minimumCost() {
            return cost("min_cost");
        }

        @Override
        public EnchantmentCost maximumCost() {
            return cost("max_cost");
        }

        @Override
        public int anvilCost() {
            return integer("anvil_cost");
        }

        @Override
        public List<EquipmentSlotGroup> activeSlots() {
            List<EquipmentSlotGroup> out = new ArrayList<>();
            JsonElement slots = json.get("slots");
            if (slots != null && slots.isJsonArray()) {
                for (JsonElement e : slots.getAsJsonArray()) {
                    EquipmentSlotGroup g = EquipmentSlotGroup.getByName(e.getAsString());
                    if (g != null) {
                        out.add(g);
                    }
                }
            }
            return out;
        }

        @Override
        public RegistryKeySet<Enchantment> exclusiveWith() {
            RegistryKeySet<Enchantment> set = keySet(RegistryKey.ENCHANTMENT, json.get("exclusive_set"));
            return set != null ? set : RegistrySet.keySet(RegistryKey.ENCHANTMENT, List.of());
        }

        @Override
        public EnchantmentBuilder description(Component description) {
            json.add("description", GsonComponentSerializer.gson().serializeToTree(description));
            return this;
        }

        @Override
        public EnchantmentBuilder supportedItems(RegistryKeySet<ItemType> items) {
            json.add("supported_items", keySet(items));
            return this;
        }

        @Override
        public EnchantmentBuilder primaryItems(RegistryKeySet<ItemType> items) {
            if (items == null) {
                json.remove("primary_items");
            } else {
                json.add("primary_items", keySet(items));
            }
            return this;
        }

        @Override
        public EnchantmentBuilder weight(int weight) {
            if (weight < 1 || weight > 1024) {
                throw new IllegalArgumentException("weight must be between 1 and 1024: " + weight);
            }
            json.addProperty("weight", weight);
            return this;
        }

        @Override
        public EnchantmentBuilder maxLevel(int level) {
            if (level < 1 || level > 255) {
                throw new IllegalArgumentException("maxLevel must be between 1 and 255: " + level);
            }
            json.addProperty("max_level", level);
            return this;
        }

        @Override
        public EnchantmentBuilder minimumCost(EnchantmentCost cost) {
            json.add("min_cost", cost(cost));
            return this;
        }

        @Override
        public EnchantmentBuilder maximumCost(EnchantmentCost cost) {
            json.add("max_cost", cost(cost));
            return this;
        }

        @Override
        public EnchantmentBuilder anvilCost(int cost) {
            if (cost < 0) {
                throw new IllegalArgumentException("anvilCost must not be negative: " + cost);
            }
            json.addProperty("anvil_cost", cost);
            return this;
        }

        @Override
        public EnchantmentBuilder activeSlots(Iterable<EquipmentSlotGroup> slots) {
            JsonArray a = new JsonArray();
            for (EquipmentSlotGroup g : slots) {
                a.add(g.toString());
            }
            json.add("slots", a);
            return this;
        }

        @Override
        public EnchantmentBuilder exclusiveWith(RegistryKeySet<Enchantment> enchantments) {
            json.add("exclusive_set", keySet(enchantments));
            return this;
        }
    }
}
