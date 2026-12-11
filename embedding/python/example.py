"""Example host: loads a plugin library, offers it `soulshale.lifecycle` with its data folder, runs
its load, enable and disable hooks and stops. Usage: python3 example.py <plugin library>"""
# SPDX-License-Identifier: Apache-2.0
import sys

from generated import soulshale_constants as c
from openbukkit_host import Host, Plugin, write_text


def main():
    host = Host(log=lambda plugin, level, message: print(f"[plugin {plugin}] {message}"))
    life = host.table("SoulLifecycle", 1, 0)
    life.data_dir = host.callback(
        "SoulLifecycle", "data_dir", lambda plugin, out: write_text(out, "plugins/hello/"), 1)
    host.provide(c.SOUL_LIFECYCLE_NAME, 1, life)
    plugin = Plugin.open(sys.argv[1])
    plugin.load(host, 1)
    plugin.enable()
    plugin.disable()
    print("host stopped")


if __name__ == "__main__":
    main()
