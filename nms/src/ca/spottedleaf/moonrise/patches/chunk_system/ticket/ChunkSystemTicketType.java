// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.patches.chunk_system.ticket;

import java.util.Comparator;
import net.minecraft.server.level.TicketType;

/**
 * Ticket types of Paper's chunk system, as plugins make their own (Iris' pregenerator retains
 * the chunks it generates with one). A plain Mojang ticket type: Soulshale's chunk system takes
 * no such tickets ({@code ChunkHolderManager.addTicketAtLevel}).
 */
public interface ChunkSystemTicketType<T> {
    static <T> TicketType create(String name, Comparator<T> identifierComparator, long timeout, int flags) {
        return new TicketType(timeout, flags);
    }

    /** A ticket type without timeout that keeps its chunks loaded (FAWE's relighter makes one). */
    static <T> TicketType create(String name, Comparator<T> identifierComparator) {
        return new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
    }
}
