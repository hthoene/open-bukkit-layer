// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.command.brigadier;

import com.mojang.brigadier.Message;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

/**
 * {@link MessageComponentSerializer}: Brigadier messages (command errors, suggestion tooltips)
 * that carry an Adventure component. Registered as its service.
 */
public final class OpenBukkitMessages implements MessageComponentSerializer {
    /** A Brigadier message made from a component; its string is the component's plain text. */
    public record ComponentMessage(Component component) implements Message {
        @Override
        public String getString() {
            return PlainTextComponentSerializer.plainText().serialize(component);
        }
    }

    /** A message as a component: its own, Mojang's text as Paper converts it (NMS mode), else its string. */
    @Override
    public Component deserialize(Message message) {
        if (message instanceof ComponentMessage m) {
            return m.component();
        }
        if (org.openbukkit.NmsMode.running()) {
            Component mojang = mojang(message);
            if (mojang != null) {
                return mojang;
            }
        }
        return Component.text(message.getString());
    }

    /** Mojang's text (NMS mode installs Mojang's texts of Brigadier's errors); null for other messages. */
    private static Component mojang(Message message) {
        return message instanceof net.minecraft.network.chat.Component text
                ? io.papermc.paper.adventure.PaperAdventure.asAdventure(text)
                : null;
    }

    @Override
    public Message serialize(Component component) {
        return new ComponentMessage(component);
    }

    /** The component of a command error's message (without its context). */
    public static Component of(com.mojang.brigadier.exceptions.CommandSyntaxException e) {
        return new OpenBukkitMessages().deserialize(e.getRawMessage());
    }
}
