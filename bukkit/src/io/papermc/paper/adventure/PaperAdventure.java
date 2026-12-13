// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.adventure;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.openbukkit.NmsMode;

/**
 * Compatibility name of Paper's bridge between Adventure and Mojang's texts (NMS mode): through
 * the JSON form both share, read and written by Mojang's own codec.
 */
public final class PaperAdventure {
    private PaperAdventure() {}

    public static net.minecraft.network.chat.Component asVanilla(Component text) {
        NmsMode.require("PaperAdventure.asVanilla");
        return text == null
                ? null
                : org.openbukkit.nms.Values.text(GsonComponentSerializer.gson().serialize(text));
    }

    public static net.minecraft.world.scores.TeamColor asVanilla(net.kyori.adventure.text.format.NamedTextColor color) {
        NmsMode.require("PaperAdventure.asVanilla");
        return color == null ? null : net.minecraft.world.scores.TeamColor.byName(color.toString());
    }

    public static Component asAdventure(net.minecraft.network.chat.Component text) {
        NmsMode.require("PaperAdventure.asAdventure");
        if (text instanceof AdventureComponent a) {
            return a.adventure;
        }
        return text == null
                ? Component.empty()
                : GsonComponentSerializer.gson().deserialize(org.openbukkit.nms.Values.toJson(text));
    }

    public static net.minecraft.resources.Identifier asVanilla(Key key) {
        NmsMode.require("PaperAdventure.asVanilla");
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(key.namespace(), key.value());
    }

    public static Key asAdventure(net.minecraft.resources.Identifier id) {
        return Key.key(id.getNamespace(), id.getPath());
    }

    public static net.minecraft.network.chat.Component asVanillaNullable(Component text) {
        return text == null ? null : asVanilla(text);
    }
}
