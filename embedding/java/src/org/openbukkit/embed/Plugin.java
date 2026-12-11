/*
 * SPDX-License-Identifier: Apache-2.0
 */
package org.openbukkit.embed;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.nio.file.Path;
import org.openbukkit.embed.ffi.SoulEntryFn;
import org.openbukkit.embed.ffi.SoulLifecycleFn;
import org.openbukkit.embed.ffi.SoulLoadFn;
import org.openbukkit.embed.ffi.SoulPluginInfo;
import org.openbukkit.embed.ffi.soulshale_h;

/** A loaded plugin library and its {@code SoulPluginInfo}. The library stays loaded. */
public final class Plugin {
    private final MemorySegment info;

    private Plugin(MemorySegment info) {
        this.info = info;
    }

    /** Loads a plugin library and reads its {@code SoulPluginInfo}. */
    public static Plugin open(Path library) {
        MemorySegment entry = SymbolLookup.libraryLookup(library, Arena.global())
                .find("soulshale_plugin_abi")
                .orElseThrow(() -> new IllegalArgumentException(library + ": no soulshale_plugin_abi"));
        MemorySegment info = SoulEntryFn.invoke(entry).reinterpret(SoulPluginInfo.sizeof());
        if (info.equals(MemorySegment.NULL) || SoulPluginInfo.abi_major(info) != Host.ABI_MAJOR) {
            throw new IllegalArgumentException(library + ": not a plugin library of ABI " + Host.ABI_MAJOR);
        }
        return new Plugin(info);
    }

    /** The plugin's {@code SoulPluginInfo}. */
    public MemorySegment info() {
        return info;
    }

    /** Runs the plugin's load hook with the host's root table under the given plugin id. */
    public void load(Host host, int id) {
        check("load", SoulLoadFn.invoke(SoulPluginInfo.load(info), host.root(), id));
    }

    /** Runs the plugin's enable hook; {@code ctx} is the host's context of the callback. */
    public void enable(MemorySegment ctx) {
        check("enable", SoulLifecycleFn.invoke(SoulPluginInfo.enable(info), ctx));
    }

    /** Runs the plugin's disable hook. */
    public void disable(MemorySegment ctx) {
        check("disable", SoulLifecycleFn.invoke(SoulPluginInfo.disable(info), ctx));
    }

    private static void check(String hook, int status) {
        if (status != soulshale_h.SOUL_STATUS_OK()) {
            throw new IllegalStateException("the plugin's " + hook + " failed with status " + status);
        }
    }
}
