// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit.compat.floodgate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.geysermc.floodgate.api.link.LinkRequestResult;
import org.geysermc.floodgate.api.link.PlayerLink;
import org.geysermc.floodgate.util.LinkedPlayer;

/** Account linking is off: no Bedrock account is linked to a Java one. */
public final class NoLinks implements PlayerLink {
    static final NoLinks INSTANCE = new NoLinks();

    private NoLinks() {}

    @Override
    public void load() {}

    @Override
    public CompletableFuture<LinkedPlayer> getLinkedPlayer(UUID bedrockId) {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<Boolean> isLinkedPlayer(UUID playerId) {
        return CompletableFuture.completedFuture(false);
    }

    @Override
    public CompletableFuture<Void> linkPlayer(UUID bedrockId, UUID javaId, String username) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Open Bukkit Layer: account linking is off"));
    }

    @Override
    public CompletableFuture<Void> unlinkPlayer(UUID javaId) {
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public CompletableFuture<?> createLinkRequest(UUID javaId, String javaUsername, String bedrockUsername) {
        return CompletableFuture.failedFuture(
                new UnsupportedOperationException("Open Bukkit Layer: account linking is off"));
    }

    @Override
    public CompletableFuture<LinkRequestResult> verifyLinkRequest(
            UUID bedrockId, String javaUsername, String bedrockUsername, String code) {
        return CompletableFuture.completedFuture(LinkRequestResult.NO_LINK_REQUESTED);
    }

    @Override
    public String getName() {
        return "none";
    }

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public long getVerifyLinkTimeout() {
        return 0;
    }

    @Override
    public boolean isAllowLinking() {
        return false;
    }

    @Override
    public void stop() {}
}
