// SPDX-License-Identifier: GPL-3.0-only
package dev.soulshale.bukkit;

import java.util.ArrayDeque;
import org.bukkit.conversations.Conversation;
import org.bukkit.conversations.ConversationAbandonedEvent;

/**
 * The conversations of one {@link org.bukkit.conversations.Conversable} (the console, a player):
 * the first one runs and gets the input, the others wait in order.
 */
final class VConversations {
    private final ArrayDeque<Conversation> queue = new ArrayDeque<>();

    synchronized boolean isConversing() {
        return !queue.isEmpty();
    }

    /** Starts a conversation (its first prompt is shown) or queues it behind the running one; false when queued. */
    boolean begin(Conversation conversation) {
        synchronized (this) {
            if (!queue.contains(conversation)) {
                queue.addLast(conversation);
            }
            if (queue.peekFirst() != conversation) {
                return false;
            }
        }
        conversation.outputNextPrompt();
        return true;
    }

    /** Ends a conversation (called by the conversation itself when it is abandoned); the next one starts. */
    void remove(Conversation conversation) {
        Conversation next;
        synchronized (this) {
            boolean wasFirst = queue.peekFirst() == conversation;
            if (!queue.remove(conversation) || !wasFirst) {
                return;
            }
            next = queue.peekFirst();
        }
        if (next != null) {
            next.outputNextPrompt();
        }
    }

    void abandon(Conversation conversation, ConversationAbandonedEvent details) {
        boolean known;
        synchronized (this) {
            known = queue.contains(conversation);
        }
        if (known) {
            // the conversation tells its listeners and calls remove()
            conversation.abandon(details);
        }
    }

    /** Hands input to the running conversation; false when there is none. */
    boolean accept(String input) {
        Conversation first;
        synchronized (this) {
            first = queue.peekFirst();
        }
        if (first == null) {
            return false;
        }
        first.acceptInput(input);
        return true;
    }
}
