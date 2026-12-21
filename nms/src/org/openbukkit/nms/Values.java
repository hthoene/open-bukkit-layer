// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.world.item.ItemStack;

/**
 * Mojang's value classes from and to the text forms the layer and Soulshale use: item stacks as
 * SNBT in Vanilla's item format, texts as JSON. Mojang's own codecs with the server's registries,
 * so the data is exactly what a Vanilla server would write.
 */
public final class Values {
    private Values() {}

    /** An item stack from its SNBT ({@code {id:"minecraft:stone",count:1,components:{...}}}); empty for "". */
    public static ItemStack item(String snbt) {
        if (snbt == null || snbt.isEmpty()) {
            return ItemStack.EMPTY;
        }
        try {
            CompoundTag tag = TagParser.parseCompoundFully(snbt);
            return ItemStack.CODEC
                    .parse(Nms.registries().createSerializationContext(NbtOps.INSTANCE), tag)
                    .getOrThrow();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("item SNBT: " + e.getMessage(), e);
        }
    }

    /** The SNBT of an item stack; "" for an empty one. */
    public static String snbt(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "";
        }
        Tag tag = ItemStack.CODEC
                .encodeStart(Nms.registries().createSerializationContext(NbtOps.INSTANCE), stack)
                .getOrThrow();
        return tag.toString();
    }

    /**
     * A compound tag from its SNBT, a copy of its own: Mojang's parser gives every empty compound
     * and list as one shared tag, which a plugin that changes the result (NBT-API) would change
     * for every later parse.
     */
    public static CompoundTag tag(String snbt) {
        try {
            return TagParser.parseCompoundFully(snbt).copy();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("SNBT: " + e.getMessage(), e);
        }
    }

    /** A text from its JSON form. */
    public static Component text(String json) {
        return ComponentSerialization.CODEC
                .parse(Nms.registries().createSerializationContext(JsonOps.INSTANCE), JsonParser.parseString(json))
                .getOrThrow();
    }

    /** The JSON form of a text. */
    public static String toJson(Component text) {
        return ComponentSerialization.CODEC
                .encodeStart(Nms.registries().createSerializationContext(JsonOps.INSTANCE), text)
                .getOrThrow()
                .toString();
    }
}
