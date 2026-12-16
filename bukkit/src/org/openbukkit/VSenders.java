// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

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

    /**
     * A command run as another entity ({@code /execute as}), as Paper's proxied sender: messages
     * and permissions are the caller's, the name is the callee's.
     */
    static org.bukkit.command.ProxiedCommandSender proxied(CommandSender caller, CommandSender callee) {
        Proxied s = Impl.create(Proxied.class);
        s.caller = caller;
        s.callee = callee;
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

        @Override
        public void sendMessage(java.util.UUID sender, String message) {
            sendMessage(message);
        }

        @Override
        public void sendMessage(java.util.UUID sender, String... messages) {
            sendMessage(messages);
        }

        @Override
        public org.bukkit.Server getServer() {
            return Layer.server;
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
            return LegacyComponentSerializer.legacySection().serialize(name());
        }

        @Override
        public Component name() {
            return block != null && block.getState() instanceof org.bukkit.block.CommandBlock command
                    ? command.name()
                    : Component.text("@");
        }

        @Override
        public void sendMessage(Component message) {
            if (block != null
                    && block.getState() instanceof VTileMachines.VCommandBlock command
                    && command.getInt("TrackOutput", 1) != 0) {
                command.lastOutput(message);
                if (command.isPlaced()) {
                    if (!NativeAccess.mergeBlockEntityData(
                            block.getWorld(),
                            block.getX(),
                            block.getY(),
                            block.getZ(),
                            java.util.Map.of("LastOutput", command.get("LastOutput")))) {
                        throw new IllegalStateException("Cannot update command block output");
                    }
                }
            }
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

    abstract static class Proxied implements org.bukkit.command.ProxiedCommandSender {
        CommandSender caller;
        CommandSender callee;

        @Override
        public CommandSender getCaller() {
            return caller;
        }

        @Override
        public CommandSender getCallee() {
            return callee;
        }

        @Override
        public String getName() {
            return callee.getName();
        }

        @Override
        public Component name() {
            return callee.name();
        }

        @Override
        public org.bukkit.Server getServer() {
            return caller.getServer();
        }

        @Override
        public void sendMessage(String message) {
            caller.sendMessage(message);
        }

        @Override
        public void sendMessage(String... messages) {
            caller.sendMessage(messages);
        }

        @Override
        public void sendMessage(Component message) {
            caller.sendMessage(message);
        }

        @Override
        public CommandSender.Spigot spigot() {
            return caller.spigot();
        }

        @Override
        public boolean hasPermission(String node) {
            return caller.hasPermission(node);
        }

        @Override
        public boolean hasPermission(Permission perm) {
            return caller.hasPermission(perm);
        }

        @Override
        public boolean isPermissionSet(String name) {
            return caller.isPermissionSet(name);
        }

        @Override
        public boolean isPermissionSet(Permission perm) {
            return caller.isPermissionSet(perm);
        }

        @Override
        public boolean isOp() {
            return caller.isOp();
        }
    }
}
