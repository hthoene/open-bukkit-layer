// SPDX-License-Identifier: Apache-2.0
package org.openbukkit.nms;

import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.level.ServerLevel;

/**
 * Network ids of entities that exist only in plugins' packets. Mojang's code and plugins take
 * them from {@code ServerLevel.ENTITY_COUNTER} (plugins also read that field directly), so the
 * counter is moved into a block of ids reserved from Soulshale's own counter; when most of a
 * block is used, the next is reserved. Checked before every packet a plugin sends and whenever
 * the shadow level hands out an id.
 */
final class EntityIds {
    private EntityIds() {}

    private static final int BLOCK = 1 << 16;
    private static final AtomicInteger COUNTER = (AtomicInteger) Fields.get(null, ServerLevel.class, "ENTITY_COUNTER");
    private static volatile int end;

    /** Reserves the first block. */
    static void init() {
        renew();
    }

    /** The next id (as {@code ServerLevel.getNextEntityId}). */
    static int next() {
        check();
        return COUNTER.incrementAndGet();
    }

    /** Reserves the next block when the counter is past the middle of its block. */
    static void check() {
        if (COUNTER.get() > end - BLOCK / 2) {
            synchronized (EntityIds.class) {
                if (COUNTER.get() > end - BLOCK / 2) {
                    renew();
                }
            }
        }
    }

    private static void renew() {
        int first = Nms.host().reserveEntityIds(BLOCK);
        COUNTER.set(first - 1);
        end = first + BLOCK - 1;
    }
}
