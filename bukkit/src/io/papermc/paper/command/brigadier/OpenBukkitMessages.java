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

    @Override
    public Component deserialize(Message message) {
        return message instanceof ComponentMessage m ? m.component() : Component.text(message.getString());
    }

    @Override
    public Message serialize(Component component) {
        return new ComponentMessage(component);
    }

    /** The component of a command error: its own when a plugin made it from one, else its text. */
    public static Component of(com.mojang.brigadier.exceptions.CommandSyntaxException e) {
        return e.getRawMessage() instanceof ComponentMessage m && e.getInput() == null
                ? m.component()
                : Component.text(String.valueOf(e.getMessage()));
    }
}
