// SPDX-License-Identifier: GPL-3.0-only
package org.geysermc.floodgate.api.link;

/** The outcome of verifying a link request. */
public enum LinkRequestResult {
    UNKNOWN_ERROR,
    ALREADY_LINKED,
    REQUEST_EXPIRED,
    NO_LINK_REQUESTED,
    INVALID_CODE,
    LINK_COMPLETED
}
