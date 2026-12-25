// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.time.Instant;
import java.util.UUID;
import net.kyori.adventure.chat.SignedMessage;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;

/**
 * A chat message as the chat events hand it out: what the player wrote, with the signature that
 * deletes it later. {@code signature} is null for an unsigned message, {@code unsignedContent}
 * for one whose text no decoration changed.
 */
record PlayerSignedMessage(
        Identity identity, Instant timestamp, String message, Signature signature, Component unsignedContent)
        implements SignedMessage {
    /** The message of {@code player}; {@code signature} is empty for an unsigned one. */
    static PlayerSignedMessage of(UUID player, String message, byte[] signature, Component decorated) {
        return new PlayerSignedMessage(
                Identity.identity(player),
                Instant.now(),
                message,
                signature.length == 0 ? null : SignedMessage.signature(signature),
                decorated.equals(Component.text(message)) ? null : decorated);
    }

    /** A line a plugin lets a player say ({@code Player.chat}): a system message, as on Paper. */
    static PlayerSignedMessage system(String message) {
        return new PlayerSignedMessage(Identity.nil(), Instant.now(), message, null, null);
    }

    @Override
    public long salt() {
        return 0;
    }
}
