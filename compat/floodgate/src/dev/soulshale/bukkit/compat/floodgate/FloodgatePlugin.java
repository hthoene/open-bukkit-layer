// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit.compat.floodgate;

import dev.soulshale.bukkit.NativeHooks;
import dev.soulshale.jvm.abi.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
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
            NativeHooks.hook(SoulEvents.event.BEDROCK_FORM_RESPONSE, Forms::answer);
        }
    }

    @Override
    public void onEnable() {
        writeKey();
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info(SoulshaleFloodgateApi.SUPPORTED
                ? "Floodgate API " + getPluginMeta().getVersion() + " on Soulshale's Bedrock frontend"
                : "Floodgate API without Bedrock players: the server has no Bedrock interface");
    }

    /**
     * Floodgate creates its key on the first start, and Geyser on the same server reads it from
     * Floodgate's folder. Soulshale's own frontend needs none, but a Geyser next to it finds one.
     */
    private void writeKey() {
        Path key = getDataFolder().toPath().resolve("key.pem");
        if (Files.exists(key)) {
            return;
        }
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        try {
            Files.createDirectories(key.getParent());
            Files.write(key, bytes);
        } catch (IOException e) {
            getLogger().warning("Could not write " + key + ": " + e);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        SoulshaleFloodgateApi.INSTANCE.forget(event.getPlayer().getUniqueId());
        Forms.forget(event.getPlayer().getUniqueId());
    }
}
