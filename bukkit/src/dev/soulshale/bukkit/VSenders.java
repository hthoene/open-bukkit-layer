// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.block.Block;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permission;

/**
 * Command senders other than players and the console: command blocks (with the permissions of
 * the console, as operators' command blocks run every command) and Paper's feedback-forwarding
 * sender of {@code Server.createCommandSender}.
 */
final class VSenders {
    private VSenders() {}

    /** The sender of a command block at a block. */
    static BlockCommandSender block(Block block) {
        CommandBlock s = Impl.create(CommandBlock.class);
        s.block = block;
        return s;
    }

    /** Paper's feedback-forwarding sender: the console's permissions, messages to {@code feedback}. */
    static CommandSender feedback(Consumer<? super Component> feedback) {
        Feedback s = Impl.create(Feedback.class);
        s.feedback = feedback;
        return s;
    }

    /** Permissions of the console: everything. */
    abstract static class Trusted implements CommandSender {
        @Override
        public boolean hasPermission(String node) {
            return true;
        }

        @Override
        public boolean hasPermission(Permission perm) {
            return true;
        }

        @Override
        public boolean isPermissionSet(String name) {
            return true;
        }

        @Override
        public boolean isPermissionSet(Permission perm) {
            return true;
        }

        @Override
        public boolean isOp() {
            return true;
        }

        @Override
        public void sendMessage(String message) {
            sendMessage(LegacyComponentSerializer.legacySection().deserialize(message));
        }

        @Override
        public void sendMessage(String... messages) {
            for (String m : messages) {
                sendMessage(m);
            }
        }

        private final CommandSender.Spigot spigot = new CommandSender.Spigot() {
            @Override
            public void sendMessage(net.md_5.bungee.api.chat.BaseComponent component) {
                Trusted.this.sendMessage(Texts.bungee(component));
            }

            @Override
            public void sendMessage(net.md_5.bungee.api.chat.BaseComponent... components) {
                Trusted.this.sendMessage(Texts.bungee(components));
            }
        };

        @Override
        public CommandSender.Spigot spigot() {
            return spigot;
        }
    }

    /** A command block: its output is not shown (Vanilla keeps it in the block). */
    abstract static class CommandBlock extends Trusted implements BlockCommandSender {
        Block block;

        @Override
        public Block getBlock() {
            return block;
        }

        @Override
        public String getName() {
            return "@";
        }

        @Override
        public Component name() {
            return Component.text("@");
        }

        @Override
        public void sendMessage(Component message) {
            // Command blocks keep their last output in the block; the layer does not write it.
        }
    }

    /** Paper's {@code FeedbackForwardingSender}. */
    abstract static class Feedback extends Trusted {
        Consumer<? super Component> feedback;

        @Override
        public String getName() {
            return "FeedbackForwardingSender";
        }

        @Override
        public Component name() {
            return Component.text(getName());
        }

        @Override
        public void sendMessage(Component message) {
            feedback.accept(message);
        }
    }
}
