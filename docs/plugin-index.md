# Plugin index and internals scan (maintainers)

The layer is measured against the plugins servers actually run. The **plugin index** is the
pinned list of the ~1000 most downloaded Paper/Spigot plugins; the **internals scan** reads their
bytecode for Paper's server internals (CraftBukkit and Paper's non-API classes, their members,
class names looked up by reflection) and ranks what the layer misses by the number of plugins
that use it.

## Files

| File | What it is |
|---|---|
| `scripts/internals-plugins.lock.json` | The index: per plugin its source (`hangar:<slug>`, `modrinth:<id>`, `spigot:<resource id>`), version, download URL, SHA-256 and downloads. Plugins that cannot be fetched have `"skip"` with the reason: `paid: ...` (premium resources), `manual: ...` (no download an official API gives, e.g. a download page; no plugin.yml), `failed: ...`. |
| `scripts/plugins.lock.json` | The scenario test's fixed set; scanned too. |
| `scripts/internals-refs.txt` | The scan's result: `<plugins>\t<kind> <ref>\t<plugin names>` (`~` = looked up by name only). The quick check holds the layer to it without downloading anything. |
| `scripts/internals-gaps.txt` | Referenced internals the layer does not have, each with its reason (`open: ...` = still to build). |

## Downloads

Jars live in a persistent cache outside the repository and are never committed or passed on:
`${SOULSHALE_PLUGIN_CACHE:-~/.cache/soulshale/plugins}/<source>/<id>-<version>.jar`, verified
against the index's SHA-256. A cached jar is never downloaded again. Only official APIs are used
(Hangar, Modrinth, Spiget's file of a free SpigotMC resource, GitHub releases with
`GITHUB_TOKEN`). Requests are slow on purpose: one request per site every 5 seconds, one after
the other, one attempt; a site that answers 429, 403 or a challenge page is left alone for the
rest of the run and its plugins are recorded as `failed`. Put a jar you fetched by hand into
`<cache>/manual/` to keep it out of the cleanup.

## Commands

```sh
scripts/internals-scan.sh            # scan the index, check against the layer (build/internals/report.md)
scripts/internals-scan.sh --write    # ... and store the result as scripts/internals-refs.txt
scripts/internals-scan.sh --pin 1000 # renew the index first (slow: hours)
scripts/plugin-index-update.sh       # the weekly update, see below
```

`build/plugin-index/progress.json` (or `build/internals/progress.json`) shows a running renewal:
pinned, downloaded, cached, skipped_paid, manual, failed, remaining.

## Weekly update

`scripts/plugin-index-update.sh` renews the index (current top 1000 and their newest 26.x
versions), downloads only what the cache lacks, reruns the scan and compares with the last run
(state in `~/.cache/soulshale/plugin-index`): new and dropped plugins, new versions, new
references, new and closed gaps. It writes `build/plugin-index/summary.md` and `signals.tsv`,
then deletes cached jars that are no longer pinned and fails when the cache is over its cap
(`--max-mb`, default 4096). It never commits or pushes.

On the test server it runs every Sunday at 13:30 (Europe/Berlin) as `soulshale-plugin-index.timer`
(installed by the core repository's `scripts/testserver/provision.sh`, user
`soulshale-plugins`, in `test.slice`); what changed reaches the signal inbox. To land a change it
reports: run `scripts/internals-scan.sh --pin 1000 --write`, then
`python3 scripts/internals_scan.py --cache ~/.cache/openbukkit --out build/internals --order-gaps --refs scripts/internals-refs.txt --missing build/internals/missing.tsv`
(adds the new missing references as `open: not built yet` and orders the file), give them their
reason, remove the ones the layer has now, commit.

Rank bands: every pinned plugin has its `rank` (1 = most downloaded, interleaved across the
sites) and its plugin.yml name in the lock. `scripts/internals-gaps.txt` is grouped into bands:
`top 500` (used by a plugin ranked 1-500 or of the fixed set: work on these first), `rank 501+`
(used only by lower ranked plugins, to see what they use) and `unreferenced`, each ordered by the
number of plugins that use the line. In the weekly signal only new gaps and missing references of
the top 500 are action items (`warn`); the ones of ranks 501+ are `info`.
