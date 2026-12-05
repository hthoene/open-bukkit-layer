// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.meta.BlockDataMeta;

/**
 * What every item meta has besides {@link VItemMeta}'s own: the block state properties a block
 * item places ({@link BlockDataMeta}, the {@code minecraft:block_state} component) and Spigot's
 * BungeeCord forms of the name and lore.
 */
public interface VItemMetaMore extends BlockDataMeta {
    String BLOCK_STATE = "minecraft:block_state";

    private VItemMeta meta() {
        return (VItemMeta) this;
    }

    // ----- BlockDataMeta

    @Override
    default boolean hasBlockData() {
        return meta().tags().get(BLOCK_STATE) instanceof Map<?, ?> m && !m.isEmpty();
    }

    /** The type's default state with the component's properties that the type has. */
    @Override
    default BlockData getBlockData(Material type) {
        BlockData base = Bukkit.createBlockData(type);
        if (!(meta().tags().get(BLOCK_STATE) instanceof Map<?, ?> props) || props.isEmpty()) {
            return base;
        }
        Map<String, String> own = properties(base);
        StringBuilder state = new StringBuilder();
        for (var e : props.entrySet()) {
            String name = String.valueOf(e.getKey());
            if (own.containsKey(name)) {
                state.append(state.isEmpty() ? "" : ",").append(name).append('=').append(e.getValue());
            }
        }
        return state.isEmpty() ? base : Bukkit.createBlockData(type, "[" + state + "]");
    }

    /** Every property of the state, as Paper keeps them; null removes the component. */
    @Override
    default void setBlockData(BlockData data) {
        Map<String, String> props = data == null ? Map.of() : properties(data);
        if (props.isEmpty()) {
            meta().tags().remove(BLOCK_STATE);
        } else {
            meta().tags().put(BLOCK_STATE, new LinkedHashMap<String, Object>(props));
        }
    }

    /** The properties of a state from its text ({@code minecraft:oak_log[axis=y]}), in order. */
    private static Map<String, String> properties(BlockData data) {
        String text = data.getAsString();
        int open = text.indexOf('[');
        Map<String, String> out = new LinkedHashMap<>();
        if (open < 0 || !text.endsWith("]")) {
            return out;
        }
        for (String p : text.substring(open + 1, text.length() - 1).split(",")) {
            int eq = p.indexOf('=');
            if (eq > 0) {
                out.put(p.substring(0, eq).trim(), p.substring(eq + 1).trim());
            }
        }
        return out;
    }

    // ----- BungeeCord chat components (Spigot's forms of the name and lore)

    default net.md_5.bungee.api.chat.BaseComponent[] getDisplayNameComponent() {
        Component name = meta().displayName();
        return name == null ? new net.md_5.bungee.api.chat.BaseComponent[0]
                : net.md_5.bungee.chat.ComponentSerializer.parse(Texts.json(name));
    }

    default void setDisplayNameComponent(net.md_5.bungee.api.chat.BaseComponent[] component) {
        displayName(component == null || component.length == 0 ? null : Texts.bungee(component));
    }

    default List<net.md_5.bungee.api.chat.BaseComponent[]> getLoreComponents() {
        List<Component> lore = meta().lore();
        if (lore == null) {
            return null;
        }
        List<net.md_5.bungee.api.chat.BaseComponent[]> out = new ArrayList<>();
        lore.forEach(line -> out.add(net.md_5.bungee.chat.ComponentSerializer.parse(Texts.json(line))));
        return out;
    }

    default void setLoreComponents(List<net.md_5.bungee.api.chat.BaseComponent[]> lines) {
        if (lines == null) {
            lore(null);
            return;
        }
        List<Component> out = new ArrayList<>();
        lines.forEach(l -> out.add(Texts.bungee(l)));
        lore(out);
    }
}
