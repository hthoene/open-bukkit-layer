# SPDX-License-Identifier: Apache-2.0
"""Plugin jars of the internals scan (scripts/internals-scan.sh): the most downloaded plugins for
Minecraft 26.x on Hangar and Modrinth (the plugin test's catalogue, scripts/plugin_test.py) and the
fixed set of scripts/plugins.lock.json (its downloads; built entries only when built before).
Downloads go into the cache; prints one <name>=<jar> line per plugin.
"""

import argparse
import concurrent.futures
import json
import os
import sys

import plugin_lock
import plugin_test as pt


def catalogue_jar(entry, cache):
    try:
        found = pt.resolve(entry)
        if not found or not found[0]:
            return None
        return pt.download(found[0], cache)
    except Exception as e:  # noqa: BLE001 - one plugin that cannot be downloaded is left out
        pt.log(f"{entry['title']}: {e}")
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", required=True)
    ap.add_argument("--out", required=True, help="folder of the catalogue")
    ap.add_argument("--top", type=int, default=200)
    ap.add_argument("--refresh", action="store_true")
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    path = os.path.join(args.out, f"catalogue-{args.top}.json")
    if args.refresh or not os.path.exists(path):
        with open(path, "w") as fh:
            json.dump(pt.catalogue(args.top)[: args.top], fh)
    with open(path) as fh:
        entries = json.load(fh)
    jars = {}
    downloads = os.path.join(args.cache, "plugin-test")
    with concurrent.futures.ThreadPoolExecutor(8) as pool:
        for entry, jar in zip(entries, pool.map(lambda e: catalogue_jar(e, downloads), entries)):
            if jar and pt.plugin_meta(jar):
                jars[pt.norm(entry["title"])] = (entry["title"], jar)
    for name, entry in plugin_lock.load(os.path.join(os.path.dirname(__file__), "plugins.lock.json")).items():
        if pt.norm(name) in jars:
            continue
        try:
            if entry["source"] == "build":
                built = os.path.join(args.cache, "pinned", f"{entry['sha256'][:16]}-{name}-built.jar")
                if os.path.exists(built):
                    jars[pt.norm(name)] = (name, built)
                continue
            jars[pt.norm(name)] = (name, plugin_lock.jar(name, entry, args.cache, None))
        except Exception as e:  # noqa: BLE001
            pt.log(f"{name}: {e}")
    for title, jar in jars.values():
        print(f"{title.replace('=', '-').replace(',', ' ').replace('~', '-')}={jar}")
    pt.log(f"{len(jars)} plugin jars of {len(entries)} catalogue entries and the fixed set")
    return 0


if __name__ == "__main__":
    sys.exit(main())
