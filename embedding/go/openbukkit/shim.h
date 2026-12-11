/* C side of the Go host: opens a plugin library and calls through its function pointers, which
 * Go cannot call directly. */
/* SPDX-License-Identifier: Apache-2.0 */
#ifndef OPENBUKKIT_SHIM_H
#define OPENBUKKIT_SHIM_H

#include "soulshale.h"

SoulHostRoot *ob_root_new(uint16_t abi_minor);
const SoulPluginInfo *ob_open(const char *path, const char **error);
SoulStatus ob_load(const SoulPluginInfo *info, const SoulHostRoot *root, SoulPluginId plugin);
SoulStatus ob_lifecycle(SoulLifecycleFn hook, SoulContext *ctx);

#endif
