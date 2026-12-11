// SPDX-License-Identifier: Apache-2.0
package net.minecraft.commands.synchronization;

import java.util.Map;

/**
 * Stand-in for Minecraft's table of command argument types by class, gone since 26.4 (argument
 * types are registry entries of their own there). Command libraries built for older versions
 * read it to map their parsers to Minecraft's argument types: an empty table makes them fall
 * back to plain arguments instead of failing to start.
 */
public final class ArgumentTypeInfos {
    private ArgumentTypeInfos() {}

    /** Argument type class to its serializer: none. */
    @SuppressWarnings("unused") // read by reflection
    private static final Map<Class<?>, Object> BY_CLASS = Map.of();
}
