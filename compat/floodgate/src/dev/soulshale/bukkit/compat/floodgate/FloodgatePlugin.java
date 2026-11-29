// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.floodgate;

import dev.soulshale.bukkit.NativeHooks;
import dev.soulshale.jvm.abi.Abi;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.geysermc.floodgate.api.InstanceHolder;

/**
 * Floodgate on Soulshale: the Floodgate API for the Bedrock players of the server's own Bedrock
 * frontend (no Geyser, no injection), with forms sent through the frontend.
 */
public final class FloodgatePlugin extends JavaPlugin implements Listener {
    public FloodgatePlugin() {}

    @Override
    public void onLoad() {
        InstanceHolder.set(SoulshaleFloodgateApi.INSTANCE, NoLinks.INSTANCE);
        if (SoulshaleFloodgateApi.SUPPORTED) {
            NativeHooks.hook(Abi.event.BEDROCK_FORM_RESPONSE, Forms::answer);
        }
    }

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(SoulshaleFloodgateApi.SUPPORTED
                ? "Floodgate API " + getPluginMeta().getVersion() + " on Soulshale's Bedrock frontend"
                : "Floodgate API without Bedrock players: the server is older than plugin ABI 1.22");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        SoulshaleFloodgateApi.INSTANCE.forget(event.getPlayer().getUniqueId());
        Forms.forget(event.getPlayer().getUniqueId());
    }
}
