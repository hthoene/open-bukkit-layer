/* SPDX-License-Identifier: Apache-2.0 */
#include <stdlib.h>
#include <string.h>

#include "_cgo_export.h"
#include "shim.h"

#if defined(_WIN32)
#include <windows.h>
#else
#include <dlfcn.h>
#endif

static _Thread_local char *ob_error;

void ob_set_error(const char *message) {
    free(ob_error);
    ob_error = message ? strdup(message) : NULL;
}

void ob_clear_error(void) { ob_set_error(NULL); }

static SoulStatus ob_last_error(SoulStrBuf *out) {
    if (ob_error == NULL) {
        return SOUL_STATUS_NOT_FOUND;
    }
    size_t len = strlen(ob_error);
    out->len = len;
    if (len > out->cap) {
        return SOUL_STATUS_BUFFER_TOO_SMALL;
    }
    memcpy(out->ptr, ob_error, len);
    return SOUL_STATUS_OK;
}

/* Stands in for every function a host does not implement. It ignores its arguments, which is
 * safe for every C calling convention of the supported targets: the caller passes and removes
 * them, and every interface function returns its status the same way. */
static SoulStatus ob_unsupported(void) {
    ob_set_error("not implemented by this host");
    return SOUL_STATUS_UNSUPPORTED;
}

void ob_fill_unsupported(void *table) {
    unsigned char *t = table;
    uint32_t size;
    memcpy(&size, t, sizeof size);
    SoulStatus (*stub)(void) = ob_unsupported;
    for (size_t at = 8; at + sizeof stub <= size; at += sizeof stub) {
        void (*slot)(void);
        memcpy(&slot, t + at, sizeof slot);
        if (slot == NULL) {
            memcpy(t + at, &stub, sizeof stub);
        }
    }
}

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
    root->last_error = ob_last_error;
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
