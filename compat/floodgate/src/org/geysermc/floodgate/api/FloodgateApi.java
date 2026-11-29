// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.util.FormBuilder;
import org.geysermc.floodgate.api.event.FloodgateEventBus;
import org.geysermc.floodgate.api.link.PlayerLink;
import org.geysermc.floodgate.api.player.FloodgatePlayer;
import org.geysermc.floodgate.api.unsafe.Unsafe;

/** Floodgate's API: the Bedrock players of Vanillite's own Bedrock frontend. */
public interface FloodgateApi {
    static FloodgateApi getInstance() {
        return InstanceHolder.getApi();
    }

    String getPlayerPrefix();

    Collection<FloodgatePlayer> getPlayers();

    int getPlayerCount();

    boolean isFloodgatePlayer(UUID uuid);

    FloodgatePlayer getPlayer(UUID uuid);

    UUID createJavaPlayerId(long xuid);

    boolean isFloodgateId(UUID uuid);

    boolean sendForm(UUID uuid, Form form);

    boolean sendForm(UUID uuid, FormBuilder<?, ?, ?> formBuilder);

    boolean closeForm(UUID uuid);

    @Deprecated
    boolean sendForm(UUID uuid, org.geysermc.cumulus.Form<?> form);

    @Deprecated
    boolean sendForm(UUID uuid, org.geysermc.cumulus.util.FormBuilder<?, ?> formBuilder);

    boolean transferPlayer(UUID uuid, String address, int port);

    CompletableFuture<Long> getXuidFor(String gamertag);

    default CompletableFuture<UUID> getUuidFor(String gamertag) {
        return getXuidFor(gamertag).thenApply(xuid -> xuid == null ? null : createJavaPlayerId(xuid));
    }

    CompletableFuture<String> getGamertagFor(long xuid);

    default FloodgateEventBus getEventBus() {
        return InstanceHolder.getEventBus();
    }

    default PlayerLink getPlayerLink() {
        return InstanceHolder.getPlayerLink();
    }

    Unsafe unsafe();
}
