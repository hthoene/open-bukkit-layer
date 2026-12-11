// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.data.SulfurCubeArchetypeRegistryEntry;
import io.papermc.paper.registry.event.OpenBukkitRegistryEventTypes.EntryAdd;
import io.papermc.paper.registry.event.RegistryComposeEvent;
import io.papermc.paper.registry.event.RegistryEvents;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.key.Key;
import org.bukkit.plugin.Plugin;

/**
 * #752: plugins change registry entries ({@code RegistryEntryAddEvent}: filtered by key or
 * predicate, by priority, monitor last, the builder filled from the entry) and add entries to the
 * registries the layer had no builder for (decorated pot patterns, sulfur cube archetypes).
 */
final class SelfTest752 {
    private SelfTest752() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    static void run() {
        Plugin plugin = (Plugin) java.lang.reflect.Proxy.newProxyInstance(
                SelfTest752.class.getClassLoader(),
                new Class<?>[] {Plugin.class},
                (proxy, m, a) -> m.getName().equals("getName") ? "Test752" : null);
        entryAdd(plugin);
        compose(plugin);
    }

    @SuppressWarnings("unchecked")
    private static void entryAdd(Plugin plugin) {
        var type = RegistryEvents.ENCHANTMENT.entryAdd();
        check(type.name().equals("registry_entry_add:minecraft:enchantment"), "entry add type name");
        List<String> seen = new ArrayList<>();
        var sharpness = TypedKey.create(RegistryKey.ENCHANTMENT, Key.key("minecraft:sharpness"));
        var raise = (EntryAdd<org.bukkit.enchantments.Enchantment>) type.newHandler(e -> {
                    seen.add("raise " + e.builder().maxLevel());
                    e.builder().maxLevel(10);
                })
                .filter(sharpness);
        var monitor = (EntryAdd<org.bukkit.enchantments.Enchantment>) type.newHandler(e -> seen.add(
                        "monitor " + e.key().key().value() + " " + e.builder().maxLevel()))
                .monitor();
        var early = (EntryAdd<org.bukkit.enchantments.Enchantment>) type.newHandler(e -> {
                    seen.add("early " + e.builder().maxLevel());
                    e.builder().anvilCost(e.builder().anvilCost());
                })
                .filter(k -> k.key().value().startsWith("sharp"))
                .priority(-5);
        check(
                raise.key() != null && raise.key().equals(sharpness) && monitor.key() == null && early.key() == null,
                "a key filter names its entry, a predicate none");
        RegistryModifications.register(plugin, monitor);
        RegistryModifications.register(plugin, raise);
        RegistryModifications.register(plugin, early);
        String json = "{\"anvil_cost\":1,\"max_level\":5,\"weight\":10,\"effects\":{\"minecraft:damage\":[]}}";
        String changed = RegistryModifications.change("minecraft:enchantment", "minecraft:sharpness", json);
        check(changed != null, "a changed entry comes back");
        JsonObject o = JsonParser.parseString(changed).getAsJsonObject();
        check(
                o.get("max_level").getAsInt() == 10 && o.get("weight").getAsInt() == 10 && o.has("effects"),
                "the builder starts from the entry and keeps what has no setter: " + changed);
        check(
                seen.equals(List.of("early 5", "raise 5", "monitor sharpness 10")),
                "handlers by priority, monitor last, filtered: " + seen);
        seen.clear();
        check(
                RegistryModifications.change("minecraft:enchantment", "minecraft:smite", json.replace("5", "6")) == null
                        && seen.equals(List.of("monitor smite 6")),
                "an entry nobody changes stays: " + seen);
    }

    @SuppressWarnings("unchecked")
    private static void compose(Plugin plugin) {
        BootstrapEvents.fire(
                plugin, RegistryEvents.DECORATED_POT_PATTERN.compose().name(), event -> {
                    var e = (RegistryComposeEvent<
                                    io.papermc.paper.block.pot.PotPatternType,
                                    io.papermc.paper.registry.data.DecoratedPotPatternRegistryEntry.Builder>)
                            event;
                    e.registry()
                            .register(
                                    TypedKey.create(RegistryKey.DECORATED_POT_PATTERN, Key.key("test:wave")),
                                    b -> b.assetId(Key.key("test:wave_pottery_pattern")));
                });
        var pot = PluginPacks.generated("Test752", "data/test/decorated_pot_pattern/wave.json");
        check(
                pot != null
                        && pot.getAsJsonObject().get("asset_id").getAsString().equals("test:wave_pottery_pattern"),
                "composed pot pattern as data pack JSON: " + pot);
        BootstrapEvents.fire(
                plugin, RegistryEvents.SULFUR_CUBE_ARCHETYPE.compose().name(), event -> {
                    var e = (RegistryComposeEvent<
                                    org.bukkit.entity.SulfurCube.Archetype, SulfurCubeArchetypeRegistryEntry.Builder>)
                            event;
                    e.registry()
                            .register(
                                    TypedKey.create(RegistryKey.SULFUR_CUBE_ARCHETYPE, Key.key("test:springy")),
                                    b -> b.items(e.getOrCreateTag(io.papermc.paper.registry.tag.TagKey.create(
                                                    RegistryKey.ITEM, "minecraft:wool")))
                                            .buoyant(true)
                                            .explosion(
                                                    SulfurCubeArchetypeRegistryEntry.ExplosionSettings.of(2, false, 60))
                                            .attributeModifiers(SulfurCubeArchetypeRegistryEntry.AttributeEntry.of(
                                                    TypedKey.create(
                                                            RegistryKey.ATTRIBUTE, Key.key("minecraft:bounciness")),
                                                    new org.bukkit.attribute.AttributeModifier(
                                                            new org.bukkit.NamespacedKey("test", "springy"),
                                                            0.75,
                                                            org.bukkit.attribute.AttributeModifier.Operation
                                                                    .ADD_NUMBER))));
                });
        var cube = PluginPacks.generated("Test752", "data/test/sulfur_cube_archetype/springy.json");
        check(cube != null, "composed sulfur cube archetype");
        JsonObject c = cube.getAsJsonObject();
        check(
                c.get("items").getAsString().equals("#minecraft:wool")
                        && c.get("buoyant").getAsBoolean()
                        && c.getAsJsonObject("explosion").get("fuse").getAsInt() == 60
                        && c.getAsJsonArray("attribute_modifiers")
                                .get(0)
                                .getAsJsonObject()
                                .get("operation")
                                .getAsString()
                                .equals("add_value")
                        && c.getAsJsonObject("sound_settings")
                                .get("hit_sound")
                                .getAsString()
                                .equals("minecraft:entity.sulfur_cube.regular.hit")
                        && c.getAsJsonObject("knockback_modifiers")
                                        .get("horizontal_power")
                                        .getAsFloat()
                                == 0.33F,
                "sulfur cube archetype as Vanilla's JSON (defaults filled): " + c);
        var builder = new RegistryBuilders2.SulfurArchetype();
        builder.load(c);
        check(
                builder.explosion().power() == 2
                        && builder.attributeModifiers().getFirst().modifier().getAmount() == 0.75,
                "an archetype read back from its JSON");
        // A registry the server does not load from data packs (game events) cannot get entries.
        check(RegistryEntries.builder(RegistryKey.GAME_EVENT) == null, "no builder for built-in registries");
    }
}
