// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.manager;

import io.papermc.paper.plugin.PermissionManager;
import io.papermc.paper.plugin.configuration.PluginMeta;
import java.io.File;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.permissions.Permissible;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.InvalidPluginException;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginLoader;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.SimplePluginManager;
import org.bukkit.plugin.UnknownDependencyException;

/**
 * The server's plugin manager under Paper's name: the object in
 * {@code SimplePluginManager.paperPluginManager}, found by plugin managers through
 * {@link #getInstance()} and its field {@code instanceManager} (the plugin lists). Every call goes
 * to the layer's plugin manager.
 */
public class PaperPluginManagerImpl implements PluginManager {
    final PaperPluginInstanceManager instanceManager;
    private final PluginManager layer;

    public PaperPluginManagerImpl(PluginManager layer, PaperPluginInstanceManager instanceManager) {
        this.layer = layer;
        this.instanceManager = instanceManager;
    }

    public static PaperPluginManagerImpl getInstance() {
        return (PaperPluginManagerImpl)
                ((SimplePluginManager) Bukkit.getServer().getPluginManager()).paperPluginManager;
    }

    /** Registers a created plugin ({@code PaperPluginInstanceManager.loadPlugin}). */
    public void loadPlugin(Plugin provided) {
        instanceManager.loadPlugin(provided);
    }

    public boolean hasDependency(String pluginIdentifier) {
        return instanceManager.hasDependency(pluginIdentifier);
    }

    @Override
    public void registerInterface(Class<? extends PluginLoader> loader) throws IllegalArgumentException {
        layer.registerInterface(loader);
    }

    @Override
    public Plugin getPlugin(String name) {
        return layer.getPlugin(name);
    }

    @Override
    public Plugin[] getPlugins() {
        return layer.getPlugins();
    }

    @Override
    public boolean isPluginEnabled(String name) {
        return layer.isPluginEnabled(name);
    }

    @Override
    public boolean isPluginEnabled(Plugin plugin) {
        return layer.isPluginEnabled(plugin);
    }

    @Override
    public Plugin loadPlugin(File file)
            throws InvalidPluginException, InvalidDescriptionException, UnknownDependencyException {
        return layer.loadPlugin(file);
    }

    @Override
    public Plugin[] loadPlugins(File directory) {
        return layer.loadPlugins(directory);
    }

    @Override
    public Plugin[] loadPlugins(File[] files) {
        return layer.loadPlugins(files);
    }

    @Override
    public void disablePlugins() {
        layer.disablePlugins();
    }

    @Override
    public void clearPlugins() {
        layer.clearPlugins();
    }

    @Override
    public void callEvent(Event event) throws IllegalStateException {
        layer.callEvent(event);
    }

    @Override
    public void registerEvents(Listener listener, Plugin plugin) {
        layer.registerEvents(listener, plugin);
    }

    @Override
    public void registerEvent(
            Class<? extends Event> event,
            Listener listener,
            EventPriority priority,
            EventExecutor executor,
            Plugin plugin) {
        layer.registerEvent(event, listener, priority, executor, plugin);
    }

    @Override
    public void registerEvent(
            Class<? extends Event> event,
            Listener listener,
            EventPriority priority,
            EventExecutor executor,
            Plugin plugin,
            boolean ignoreCancelled) {
        layer.registerEvent(event, listener, priority, executor, plugin, ignoreCancelled);
    }

    @Override
    public void enablePlugin(Plugin plugin) {
        layer.enablePlugin(plugin);
    }

    @Override
    public void disablePlugin(Plugin plugin) {
        layer.disablePlugin(plugin);
    }

    @Override
    public Permission getPermission(String name) {
        return layer.getPermission(name);
    }

    @Override
    public void addPermission(Permission perm) {
        layer.addPermission(perm);
    }

    @Override
    public void removePermission(Permission perm) {
        layer.removePermission(perm);
    }

    @Override
    public void removePermission(String name) {
        layer.removePermission(name);
    }

    @Override
    public Set<Permission> getDefaultPermissions(boolean op) {
        return layer.getDefaultPermissions(op);
    }

    @Override
    public void recalculatePermissionDefaults(Permission perm) {
        layer.recalculatePermissionDefaults(perm);
    }

    @Override
    public void subscribeToPermission(String permission, Permissible permissible) {
        layer.subscribeToPermission(permission, permissible);
    }

    @Override
    public void unsubscribeFromPermission(String permission, Permissible permissible) {
        layer.unsubscribeFromPermission(permission, permissible);
    }

    @Override
    public Set<Permissible> getPermissionSubscriptions(String permission) {
        return layer.getPermissionSubscriptions(permission);
    }

    @Override
    public void subscribeToDefaultPerms(boolean op, Permissible permissible) {
        layer.subscribeToDefaultPerms(op, permissible);
    }

    @Override
    public void unsubscribeFromDefaultPerms(boolean op, Permissible permissible) {
        layer.unsubscribeFromDefaultPerms(op, permissible);
    }

    @Override
    public Set<Permissible> getDefaultPermSubscriptions(boolean op) {
        return layer.getDefaultPermSubscriptions(op);
    }

    @Override
    public Set<Permission> getPermissions() {
        return layer.getPermissions();
    }

    @Override
    public void addPermissions(List<Permission> perm) {
        layer.addPermissions(perm);
    }

    @Override
    public void clearPermissions() {
        layer.clearPermissions();
    }

    @Override
    public boolean useTimings() {
        return layer.useTimings();
    }

    @Override
    public boolean isTransitiveDependency(PluginMeta plugin, PluginMeta depend) {
        return layer.isTransitiveDependency(plugin, depend);
    }

    @Override
    public void overridePermissionManager(Plugin plugin, PermissionManager permissionManager) {
        layer.overridePermissionManager(plugin, permissionManager);
    }
}
