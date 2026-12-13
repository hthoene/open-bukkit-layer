// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.crypticlib.lifecycle;

/** Compile-time stand-in of a task Craftorithm runs in a phase. */
public interface LifecycleTask {
    void onLifecycle(pers.yufiria.craftorithm.crypticlib.CrypticLibPlugin plugin, LifecyclePhase phase);
}
