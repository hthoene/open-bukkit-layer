// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.command.brigadier.argument;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.soulshale.bukkit.Impl;
import dev.soulshale.bukkit.Snbt;
import dev.soulshale.bukkit.VItemStack;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.inventory.ItemStack;

/**
 * Paper's Vanilla argument types ({@code ArgumentTypes}): the item stack here, most others in
 * {@link VanillaArguments}; the rest throw naming themselves (through {@link Impl}). Registered as the service of
 * {@link VanillaArgumentProvider} (in its package: the interface is not public).
 */
public abstract class SoulshaleArguments extends VanillaArguments {
    private static final SimpleCommandExceptionType BAD_ITEM = new SimpleCommandExceptionType(new LiteralMessage("Invalid item"));

    protected SoulshaleArguments() {}

    /** An item as Vanilla's {@code item_stack} argument reads it: {@code id[component=value,!component,...]}. */
    @Override
    public ArgumentType<ItemStack> itemStack() {
        return new ArgumentType<>() {
            @Override
            public ItemStack parse(StringReader reader) throws CommandSyntaxException {
                return readItem(reader);
            }

            @Override
            public java.util.Collection<String> getExamples() {
                return List.of("stick", "minecraft:stick", "stick[minecraft:max_stack_size=1]");
            }
        };
    }

    static ItemStack readItem(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        while (reader.canRead() && isIdChar(reader.peek())) {
            reader.skip();
        }
        String id = reader.getString().substring(start, reader.getCursor());
        if (id.isEmpty()) {
            throw BAD_ITEM.createWithContext(reader);
        }
        Map<String, Object> components = new LinkedHashMap<>();
        if (reader.canRead() && reader.peek() == '[') {
            reader.skip();
            reader.skipWhitespace();
            while (reader.canRead() && reader.peek() != ']') {
                boolean removed = reader.peek() == '!';
                if (removed) {
                    reader.skip();
                }
                int keyStart = reader.getCursor();
                while (reader.canRead() && isIdChar(reader.peek())) {
                    reader.skip();
                }
                String key = reader.getString().substring(keyStart, reader.getCursor());
                if (key.isEmpty()) {
                    throw BAD_ITEM.createWithContext(reader);
                }
                if (!key.contains(":")) {
                    key = "minecraft:" + key;
                }
                reader.skipWhitespace();
                if (removed) {
                    components.put("!" + key, Map.of());
                } else {
                    reader.expect('=');
                    int[] end = new int[1];
                    try {
                        components.put(key, Snbt.parsePrefix(reader.getString(), reader.getCursor(), end));
                    } catch (IllegalArgumentException e) {
                        throw BAD_ITEM.createWithContext(reader);
                    }
                    reader.setCursor(end[0]);
                }
                reader.skipWhitespace();
                if (reader.canRead() && reader.peek() == ',') {
                    reader.skip();
                    reader.skipWhitespace();
                } else if (!reader.canRead() || reader.peek() != ']') {
                    throw BAD_ITEM.createWithContext(reader);
                }
            }
            reader.expect(']');
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", id.contains(":") ? id : "minecraft:" + id);
        item.put("count", 1);
        if (!components.isEmpty()) {
            item.put("components", components);
        }
        VItemStack stack = VItemStack.fromSnbt(Snbt.write(item));
        if (stack.isEmpty()) {
            throw BAD_ITEM.createWithContext(reader);
        }
        return stack;
    }

    private static boolean isIdChar(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.' || c == '/' || c == ':';
    }
}
