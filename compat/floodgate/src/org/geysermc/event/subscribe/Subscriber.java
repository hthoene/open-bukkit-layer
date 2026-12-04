// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.event.subscribe;

/** A subscription on Floodgate's event bus. */
public interface Subscriber<T> {
    Class<T> eventClass();

    void invoke(T event) throws Throwable;
}
