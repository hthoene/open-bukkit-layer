/* SPDX-License-Identifier: Apache-2.0 */
#include <stdlib.h>

#include "_cgo_export.h"
#include "shim.h"

#if defined(_WIN32)
#include <windows.h>
#else
#include <dlfcn.h>
#endif

SoulHostRoot *ob_root_new(uint16_t abi_minor) {
    SoulHostRoot *root = calloc(1, sizeof *root);
    if (root == NULL) {
        return NULL;
    }
    root->size = sizeof *root;
    root->abi_major = 1;
    root->abi_minor = abi_minor;
    root->interface = (const void *(*)(SoulPluginId, SoulStr, uint16_t, uint16_t, uint16_t *))goSoulInterface;
    root->log = goSoulLog;
    root->last_error = goSoulLastError;
    return root;
}

const SoulPluginInfo *ob_open(const char *path, const char **error) {
#if defined(_WIN32)
    HMODULE lib = LoadLibraryA(path);
    SoulEntryFn entry = lib ? (SoulEntryFn)(void (*)(void))GetProcAddress(lib, "soulshale_plugin_abi") : NULL;
    *error = entry ? NULL : "cannot load the library or find soulshale_plugin_abi";
#else
    void *lib = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    SoulEntryFn entry = NULL;
    if (lib != NULL) {
        *(void **)&entry = dlsym(lib, "soulshale_plugin_abi");
    }
    *error = entry ? NULL : dlerror();
#endif
    return entry ? entry() : NULL;
}

SoulStatus ob_load(const SoulPluginInfo *info, const SoulHostRoot *root, SoulPluginId plugin) {
    return info->load(root, plugin);
}

SoulStatus ob_lifecycle(SoulLifecycleFn hook, SoulContext *ctx) { return hook(ctx); }
