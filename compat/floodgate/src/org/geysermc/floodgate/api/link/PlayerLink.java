// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.link;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.geysermc.floodgate.util.LinkedPlayer;

/** Links between Bedrock and Java accounts. */
public interface PlayerLink {
    void load();

    CompletableFuture<LinkedPlayer> getLinkedPlayer(UUID bedrockId);

    CompletableFuture<Boolean> isLinkedPlayer(UUID playerId);

    CompletableFuture<Void> linkPlayer(UUID bedrockId, UUID javaId, String username);

    CompletableFuture<Void> unlinkPlayer(UUID javaId);

    CompletableFuture<?> createLinkRequest(UUID javaId, String javaUsername, String bedrockUsername);

    CompletableFuture<LinkRequestResult> verifyLinkRequest(
            UUID bedrockId, String javaUsername, String bedrockUsername, String code);

    String getName();

    boolean isEnabled();

    long getVerifyLinkTimeout();

    boolean isAllowLinking();

    default boolean isEnabledAndAllowed() {
        return isEnabled() && isAllowLinking();
    }

    void stop();
}
