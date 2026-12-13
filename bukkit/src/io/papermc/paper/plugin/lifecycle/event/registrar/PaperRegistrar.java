// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.lifecycle.event.registrar;

import io.papermc.paper.plugin.lifecycle.event.LifecycleEventOwner;

/** A registrar that knows the owner of the handler that runs (Paper's name). */
public interface PaperRegistrar<O extends LifecycleEventOwner> extends Registrar {
    void setCurrentContext(O owner);

    default void invalidate() {}
}
