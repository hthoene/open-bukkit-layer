// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.time.Instant;
import java.util.UUID;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;

/**
 * A player's chat message as the chat events hand it out: sent by the player (not a system
 * message), unsigned (the server does not check chat signatures).
 */
record PlayerSignedMessage(Identity identity, Instant timestamp, String message) implements SignedMessage {
    PlayerSignedMessage(UUID player, String message) {
        this(Identity.identity(player), Instant.now(), message);
    }

    @Override
    public long salt() {
        return 0;
    }

    @Override
    public Signature signature() {
        return null;
    }

    @Override
    public Component unsignedContent() {
        return null;
    }
}
