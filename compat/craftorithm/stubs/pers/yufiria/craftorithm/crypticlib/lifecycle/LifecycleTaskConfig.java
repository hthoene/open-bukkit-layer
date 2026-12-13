// SPDX-License-Identifier: GPL-3.0-only
package pers.yufiria.craftorithm.crypticlib.lifecycle;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Compile-time stand-in: marks a class whose instance Craftorithm runs in the phases given. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface LifecycleTaskConfig {
    LifecycleSchedule[] schedules();
}
