/* A minimal plugin library for the example hosts: logs from its hooks and reads its data
 * folder through the host's `soulshale.lifecycle` table. Build it as a shared library:
 * cc -shared -fPIC -I../include -o libhello.so hello.c */
/* SPDX-License-Identifier: Apache-2.0 */
#include <string.h>

#include "soulshale.h"

#if defined(_WIN32)
#define HELLO_EXPORT __declspec(dllexport)
#else
#define HELLO_EXPORT __attribute__((visibility("default")))
#endif

static const SoulHostRoot *root;
static SoulPluginId self;

static SoulStr str(const char *s) {
    SoulStr out = {(const uint8_t *)s, strlen(s)};
    return out;
}

static void say(const char *message) { root->log(self, SOUL_LOG_LEVEL_INFO, str(message)); }

static SoulStatus load(const SoulHostRoot *host, SoulPluginId plugin) {
    root = host;
    self = plugin;
    say("hello from load");
    const SoulLifecycle *life = root->interface(plugin, str(SOUL_LIFECYCLE_NAME), SOUL_LIFECYCLE_MAJOR, 0, NULL);
    if (life == NULL) {
        say("the host has no soulshale.lifecycle");
        return SOUL_STATUS_ERROR;
    }
    char dir[256];
    SoulStrBuf out = {(uint8_t *)dir, sizeof dir - 1, 0};
    if (life->data_dir(plugin, &out) != SOUL_STATUS_OK || out.len > out.cap) {
        say("no data folder");
        return SOUL_STATUS_ERROR;
    }
    char line[300] = "data folder: ";
    dir[out.len] = 0;
    strncat(line, dir, sizeof line - strlen(line) - 1);
    say(line);
    return SOUL_STATUS_OK;
}

static SoulStatus enable(SoulContext *ctx) {
    (void)ctx;
    say("enabled");
    return SOUL_STATUS_OK;
}

static SoulStatus disable(SoulContext *ctx) {
    (void)ctx;
    say("disabled");
    return SOUL_STATUS_OK;
}

static SoulPluginInfo info;

HELLO_EXPORT const SoulPluginInfo *soulshale_plugin_abi(void) {
    info.size = sizeof info;
    info.abi_major = 1;
    info.abi_minor = 0;
    info.panic_strategy = SOUL_PANIC_STRATEGY_UNWIND;
    info.sdk_version = str("hello-c");
    info.target = str("native");
    info.load = load;
    info.enable = enable;
    info.disable = disable;
    return &info;
}
