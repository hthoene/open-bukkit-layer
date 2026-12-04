// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api;

import org.geysermc.floodgate.api.event.FloodgateEventBus;
import org.geysermc.floodgate.api.link.PlayerLink;

/** Where {@link FloodgateApi#getInstance()} finds the API. */
public final class InstanceHolder {
    private static volatile FloodgateApi api;
    private static volatile PlayerLink link;

    public InstanceHolder() {}

    /** Sets the API once (Soulshale's floodgate plugin); later calls change nothing. */
    public static synchronized boolean set(FloodgateApi floodgateApi, PlayerLink playerLink) {
        if (api != null) {
            return false;
        }
        api = floodgateApi;
        link = playerLink;
        return true;
    }

    public static FloodgateApi getApi() {
        return api;
    }

    public static PlayerLink getPlayerLink() {
        return link;
    }

    /** Floodgate's event bus: subscriptions are accepted, Soulshale fires no Floodgate events. */
    public static FloodgateEventBus getEventBus() {
        return FloodgateEventBus.NONE;
    }
}
