/*
 * Example host: loads a plugin library, offers it soulshale.lifecycle with its data folder, runs
 * its load, enable and disable hooks and stops. Usage: java Example <plugin library>
 * SPDX-License-Identifier: Apache-2.0
 */
package org.openbukkit.embed;

import java.lang.foreign.MemorySegment;
import java.nio.file.Path;
import org.openbukkit.embed.ffi.SoulLifecycle;
import org.openbukkit.embed.ffi.soulshale_h;

/** Runs a plugin library's hooks once. */
public final class Example {
    private Example() {}

    public static void main(String[] args) {
        try (Host host =
                new Host((plugin, level, message) -> System.out.println("[plugin " + plugin + "] " + message))) {
            MemorySegment lifecycle = host.table(SoulLifecycle.layout());
            short major = (short) soulshale_h.SOUL_LIFECYCLE_MAJOR();
            SoulLifecycle.major(lifecycle, major);
            SoulLifecycle.data_dir(
                    lifecycle,
                    SoulLifecycle.data_dir.allocate(
                            (plugin, out) -> Host.writeText(out, "plugins/hello/"), host.arena()));
            host.provide("soulshale.lifecycle", major, (short) 0, lifecycle);
            Plugin plugin = Plugin.open(Path.of(args[0]));
            plugin.load(host, 1);
            plugin.enable(MemorySegment.NULL);
            plugin.disable(MemorySegment.NULL);
        }
        System.out.println("host stopped");
    }
}
