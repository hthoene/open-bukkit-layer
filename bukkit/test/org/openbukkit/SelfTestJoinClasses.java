// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.List;

/** The classes of the first joins are loaded without running their code, and a stale list does no harm. */
final class SelfTestJoinClasses {
    private SelfTestJoinClasses() {}

    private static boolean ran;

    static final class Sample {
        static {
            ran = true;
        }
    }

    static void run() {
        int loaded = JoinClasses.load(List.of(
                "s" + SelfTestJoinClasses.class.getName() + "$Sample",
                "sorg.openbukkit.Gone",
                "pNoSuchPlugin\tsome.Listener",
                "eNO_SUCH_ENTITY",
                "eCOW",
                "?",
                ""));
        if (loaded != 2) {
            throw new AssertionError("join classes: loaded " + loaded);
        }
        if (ran) {
            throw new AssertionError("join classes: a class was initialized");
        }
    }
}
