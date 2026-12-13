// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.threadedregions.scheduler;

/**
 * Compatibility name of the asynchronous scheduler: the layer's ({@code org.openbukkit.VFolia}) is
 * one. Plugins look for this class to know the server has Paper's schedulers (Towny).
 */
public abstract class FoliaAsyncScheduler implements AsyncScheduler {}
