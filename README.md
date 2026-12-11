# Open Bukkit Layer

**Paper and Spigot plugins for any server.** The Open Bukkit Layer implements the Bukkit, Spigot
and Paper API on top of a server's plugin interface. It runs today on
[Soulshale](https://github.com/hthoene/soulshale).

Not affiliated with Mojang, Microsoft or the Bukkit project. "Bukkit" only describes the plugin
API the layer is compatible with.

> **Beta.** Not every plugin runs yet. Back up your server and report problems in the
> [issues](https://github.com/hthoene/open-bukkit-layer/issues).

## Use it

1. Put your Paper or Spigot plugin jars into the server's `plugins/` folder.
2. Start Soulshale.

That's all. Soulshale downloads the Open Bukkit Layer and, if needed, a Java runtime by itself.
Without plugin jars there is no Java and no extra cost.

More: [Spigot and Paper plugins](https://docs.soulshale.org/guides/spigot-paper-plugins) in the
Soulshale documentation.

## What works

- **Tested plugins:** EssentialsX (with Chat and Spawn), LuckPerms, Vault, WorldEdit,
  FastAsyncWorldEdit, Citizens, Multiverse, GrimAC and more.
- Commands with tab completion, permissions, the common events, plugin world generators and
  plugins built for older API versions.
- API methods that are not done yet fail with a clear message that names them.
- Proximity voice chat (Simple Voice Chat, Plasmo Voice): open the plugin's UDP port (Simple
  Voice Chat: `24454`; Plasmo Voice: the server's port number) in the firewall, in Docker
  publish it as UDP (`-p 24454:24454/udp`).

Some plugins reach into a server's internals. For those the layer ships its own compatibility
adapters (`plugins/openbukkit/compat/openbukkit-compat-<plugin>.jar`). They are made by the Open
Bukkit Layer, not by the plugins' authors: please report problems with them here, not to the plugin.

## Use it in another server

The Open Bukkit Layer is not tied to Soulshale. It talks to the server only through Soulshale's
plugin interface, a plain C interface, so other server projects can host it as well and run Paper
and Spigot plugins with it.

> **Heads-up:** the interface is still being reworked to make this easier for other servers.
> Expect breaking changes until that is done.

## Build from source

Needs Rust (stable) and a JDK of the Java release `java` in `package/plugin.toml` names, or newer.

```sh
scripts/build.sh            # output in build/dist/plugins/
scripts/api-coverage.sh     # share of the Paper API implemented, per package (build/api-coverage/)
SOULSHALE_EULA=true SOULSHALE_BIN=<soulshale> LOADBOT_BIN=<loadbot> scripts/plugin-test.sh
                            # runs the most used plugins on Soulshale (build/plugin-test/report.md)
python3 scripts/provenance.py headers   # no foreign licence headers or Minecraft files
python3 scripts/provenance.py clones    # clone detection against related projects (slow)
```

## License

The JVM host (`openbukkit-jvm/`) and `scripts/` are Apache-2.0; everything else, including the
Bukkit/Paper API implementation, is GPL-3.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE). No code is copied from CraftBukkit,
Spigot, Paper or Folia.
