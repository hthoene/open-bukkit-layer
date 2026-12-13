// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.crypticlib.lifecycle;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/** Compile-time stand-in: the phase a task runs in. */
@Retention(RetentionPolicy.RUNTIME)
public @interface LifecycleSchedule {
    LifecyclePhase phase();
}
