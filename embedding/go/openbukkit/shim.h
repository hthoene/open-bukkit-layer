/* C side of the Go host: opens a plugin library and calls through its function pointers, which
 * Go cannot call directly; keeps each thread's last error (Go has no thread-local state). */
/* SPDX-License-Identifier: Apache-2.0 */
#ifndef OPENBUKKIT_SHIM_H
#define OPENBUKKIT_SHIM_H

#include "soulshale.h"

SoulHostRoot *ob_root_new(uint16_t abi_minor);
const SoulPluginInfo *ob_open(const char *path, const char **error);
SoulStatus ob_load(const SoulPluginInfo *info, const SoulHostRoot *root, SoulPluginId plugin);
SoulStatus ob_lifecycle(SoulLifecycleFn hook, SoulContext *ctx);
/* This thread's last error for the root table's last_error (copied), or none. */
void ob_set_error(const char *message);
void ob_clear_error(void);
/* Fills every null slot of an interface table with a function answering UNSUPPORTED. */
void ob_fill_unsupported(void *table);

#endif
