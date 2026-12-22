// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.lang.foreign.MemorySegment;
import org.openbukkit.abi.*;
import org.openbukkit.jvm.Native;

/**
 * The server's {@code WORLD_INIT} (events 1.46): a built world before its first chunk, where the
 * {@code WorldInitEvent} of a world a plugin creates belongs ({@link VServerWorlds#initCreated}).
 */
final class WorldInit {
    private WorldInit() {}

    /** Whether the server announces built worlds. */
    static final boolean ANNOUNCED = NativeProps.hasEvents46();

    static void subscribe() {
        if (ANNOUNCED) {
            // Nested: it fires inside the plugin's own call that creates the world.
            Api.subscribe(
                    SoulEvents.EVENT_WORLD_INIT,
                    SoulCore.PRIORITY_NORMAL,
                    SoulEvents.SUBSCRIBE_FLAG_NESTED,
                    Native.upcall(WorldInit.class, "run", SoulEvents.Fn.EventFn),
                    MemorySegment.NULL);
        }
    }

    @SuppressWarnings("unused")
    private static int run(MemorySegment user, MemorySegment ctx, MemorySegment header) {
        MemorySegment previous = Ctx.callback();
        Ctx.set(ctx);
        try {
            MemorySegment world = header.reinterpret(SoulEvents.WorldLoadEvent.SIZE);
            Layer.server.initCreated(Events.str(world, SoulEvents.WorldLoadEvent.dimension), true);
        } catch (Throwable t) {
            RepeatedErrors.log(SoulCore.LOG_LEVEL_ERROR, "A world's initialization failed", t);
        } finally {
            Ctx.set(previous);
        }
        return SoulCore.STATUS_OK;
    }
}
