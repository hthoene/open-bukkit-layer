// SPDX-License-Identifier: GPL-3.0-only
package org.bukkit.craftbukkit.command;

import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ProxiedCommandSender;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;

/**
 * A command run as another sender on Mojang's command source (NMS mode), under CraftBukkit's
 * name: command libraries (CommandAPI's native executors) extend it. Messages, permissions and
 * operator status are the caller's, the name and the server the callee's.
 */
public class ProxiedNativeCommandSender implements ProxiedCommandSender {
    private final net.minecraft.commands.CommandSourceStack orig;
    private final CommandSender caller;
    private final CommandSender callee;

    public ProxiedNativeCommandSender(
            net.minecraft.commands.CommandSourceStack orig, CommandSender caller, CommandSender callee) {
        this.orig = orig;
        this.caller = caller;
        this.callee = callee;
    }

    public net.minecraft.commands.CommandSourceStack getHandle() {
        return orig;
    }

    @Override
    public CommandSender getCaller() {
        return caller;
    }

    @Override
    public CommandSender getCallee() {
        return callee;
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
    public void sendMessage(UUID sender, String message) {
        caller.sendMessage(sender, message);
    }

    @Override
    public void sendMessage(UUID sender, String... messages) {
        caller.sendMessage(sender, messages);
    }

    @Override
    public Server getServer() {
        return callee.getServer();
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
    public boolean isPermissionSet(String name) {
        return caller.isPermissionSet(name);
    }

    @Override
    public boolean isPermissionSet(Permission perm) {
        return caller.isPermissionSet(perm);
    }

    @Override
    public boolean hasPermission(String name) {
        return caller.hasPermission(name);
    }

    @Override
    public boolean hasPermission(Permission perm) {
        return caller.hasPermission(perm);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value) {
        return caller.addAttachment(plugin, name, value);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin) {
        return caller.addAttachment(plugin);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value, int ticks) {
        return caller.addAttachment(plugin, name, value, ticks);
    }

    @Override
    public PermissionAttachment addAttachment(Plugin plugin, int ticks) {
        return caller.addAttachment(plugin, ticks);
    }

    @Override
    public void removeAttachment(PermissionAttachment attachment) {
        caller.removeAttachment(attachment);
    }

    @Override
    public void recalculatePermissions() {
        caller.recalculatePermissions();
    }

    @Override
    public Set<PermissionAttachmentInfo> getEffectivePermissions() {
        return caller.getEffectivePermissions();
    }

    @Override
    public boolean isOp() {
        return caller.isOp();
    }

    @Override
    public void setOp(boolean value) {
        caller.setOp(value);
    }

    @Override
    public CommandSender.Spigot spigot() {
        return caller.spigot();
    }
}
