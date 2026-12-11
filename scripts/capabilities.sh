#!/usr/bin/env bash
# Capability matrix (docs/capabilities.md): the interface functions the layer calls, the Bukkit
# API methods that reach them, and what the plugins of scripts/plugins.lock.json reach
# (scripts/capabilities.py). The plugin jars are downloaded by their SHA-256 into the cache, never
# into the repository. Run it again after changing the layer or the lock file.
# SPDX-License-Identifier: Apache-2.0
source "$(dirname "$0")/env.sh"
fetch_libraries
exec python3 "$ROOT/scripts/capabilities.py" --api "$CLASSPATH_LIBS" --cache "$CACHE/plugin-jars" "$@"
