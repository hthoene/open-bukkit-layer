# SPDX-License-Identifier: Apache-2.0
"""Plugin jars of the internals scan (scripts/internals-scan.sh).

The scanned plugins are pinned in scripts/internals-plugins.lock.json: the most downloaded Paper
and Spigot plugins on Hangar, Modrinth and SpigotMC (through the Spiget API), each with its
version, download URL and SHA-256 in the format of scripts/plugins.lock.json, plus the plugins
that cannot be fetched (with "skip": the reason; paid ones as "paid: ...", ones without a
download an API can give as "manual: ..."). The fixed set of scripts/plugins.lock.json is
scanned too (its downloads; built entries only when built before).

Jars live in a persistent cache outside the repository, never in it:
  ${SOULSHALE_PLUGIN_CACHE:-~/.cache/soulshale/plugins}/<source>/<id>-<version>.jar
A cached jar is verified against the lock's SHA-256 and never downloaded again. Downloads are
slow on purpose: strictly one after the other, a pause between them and between API requests,
and plugin_test.http backs off on 429 and rate-limited 403. Only official APIs are used
(Modrinth, Hangar, Spiget's file of a free SpigotMC resource, GitHub releases with a token):
whatever cannot be fetched that way is recorded as "manual". The jars are for scanning only.

Modes:
  (default)   prints one <name>=<jar> line per pinned plugin, downloading only missing jars.
  --pin N     renews the lock: the N most downloaded plugins (interleaved by rank across the
              three sites, deduplicated by title and by plugin.yml name), each one's newest
              26.x version. Progress in <out>/progress.json.
  --summary   compares the lock, refs.txt and the check's report.md with the last run's
              (scripts/plugin-index-update.sh): <out>/summary.md and signals.tsv. Only new gaps
              of the top TOP_BAND plugins are action items (warn); the others are info.
  --order-gaps  rewrites scripts/internals-gaps.txt from --refs: the references of --missing
              added as "open: not built yet", the lines grouped by rank band (used by a top
              TOP_BAND plugin, else only by lower ranked ones), each band ordered by the number
              of plugins that use the line.
  --clean     deletes cached jars the lock does not pin (keeps <cache>/manual/), fails (exit 3)
              when the cache is larger than --max-mb.
"""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import urllib.request

import plugin_lock
import plugin_test as pt

LOCK = os.path.join(os.path.dirname(os.path.abspath(__file__)), "internals-plugins.lock.json")
FIXED = os.path.join(os.path.dirname(os.path.abspath(__file__)), "plugins.lock.json")
# Seconds between two requests to one site (API calls and downloads alike): far below every
# site's limit.
PAUSE = 5.0
# SpigotMC resources count when updated in the last year and tested on 1.21 or 26.x.
SPIGOT_MAX_AGE = 365 * 86400
# Plugins up to this rank (lock "rank") are the top band: their gaps are worked on first and new
# ones are action items; the plugins after it are scanned to see what they use.
TOP_BAND = 500
GAPS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "internals-gaps.txt")


def plugin_cache():
    return os.environ.get("SOULSHALE_PLUGIN_CACHE") or os.path.expanduser("~/.cache/soulshale/plugins")


class Blocked(Exception):
    """A site answered 429, 403 or a challenge: it is left alone for the rest of the run."""


class Polite:
    """The HTTP GET of every request of this script (it replaces plugin_test.http): one request
    per site every PAUSE seconds, one attempt, and a site that answers 429, 403 or a challenge
    page is not asked again in this run (its plugins are recorded as failed with the reason)."""

    def __init__(self):
        self.last, self.blocked = {}, {}

    def __call__(self, url, attempts=1, headers=None):
        host = urllib.parse.urlparse(url).netloc
        if host in self.blocked:
            raise Blocked(f"{host} stopped this run ({self.blocked[host]})")
        wait = self.last.get(host, 0) + PAUSE - time.monotonic()
        if wait > 0:
            time.sleep(wait)
        req = urllib.request.Request(url, headers={"User-Agent": pt.UA, **(headers or {})})
        try:
            with urllib.request.urlopen(req, timeout=120) as r:
                final = urllib.parse.urlparse(r.geturl()).netloc
                data = r.read()
                if final != host:
                    self.last[final] = time.monotonic()
                if r.headers.get("cf-mitigated") or (b"challenge-platform" in data[:20000]
                                                     and "html" in r.headers.get("Content-Type", "")):
                    self.blocked[final] = "challenge page"
                    raise Blocked(f"{final} answered with a challenge page; left alone for the rest of the run")
                return data
        except urllib.error.HTTPError as e:
            if e.code in (403, 429) or e.headers.get("cf-mitigated"):
                where = urllib.parse.urlparse(e.url or url).netloc or host
                self.blocked[where] = f"HTTP {e.code}"
                pt.log(f"{where}: HTTP {e.code}; left alone for the rest of the run")
                raise Blocked(f"{where} answered HTTP {e.code}") from e
            raise
        finally:
            self.last[host] = time.monotonic()


HTTP = Polite()


def safe(s):
    return re.sub(r"[^A-Za-z0-9._+-]", "_", str(s))[:80]


def cached_path(cache, name, entry):
    source, _, ident = entry["source"].partition(":")
    return os.path.join(cache, safe(source), f"{safe(ident or name)}-{safe(entry.get('version') or entry['sha256'][:16])}.jar")


def cached_jar(cache, name, entry):
    """The verified jar of a lock entry: from the cache, else downloaded once."""
    path = cached_path(cache, name, entry)
    if os.path.exists(path):
        if plugin_lock.sha256(path) != entry["sha256"]:
            raise RuntimeError(f"{path}: SHA-256 differs from the lock")
        return path
    return plugin_lock.fetch_verified(entry["url"], entry["sha256"], path)


# ---------------------------------------------------------------- catalogue

def hangar_top(n):
    """Hangar's most downloaded Paper plugins that support a 26.x version."""
    out = []
    for offset in range(0, 25 * 200, 25):
        q = urllib.parse.urlencode({"limit": 25, "offset": offset, "sort": "-downloads", "platform": "PAPER"})
        res = pt.http_json(f"https://hangar.papermc.io/api/v1/projects?{q}")["result"]
        for p in res:
            if any(v.startswith("26.") for v in (p.get("supportedPlatforms") or {}).get("PAPER", [])):
                out.append({"source": "hangar", "id": p["namespace"]["slug"], "slug": p["namespace"]["slug"],
                            "title": p["name"], "downloads": p["stats"]["downloads"]})
        if len(res) < 25 or len(out) >= n:
            break
    return out[:n]


def hangar_jar(entry):
    """(url, version) of a Hangar project's newest Paper jar for 26.x, Release channel first."""
    for channel in ("Release", None):
        params = {"limit": 25, "platform": "PAPER", **({"channel": channel} if channel else {})}
        res = pt.http_json(f"https://hangar.papermc.io/api/v1/projects/{entry['id']}/versions?"
                           + urllib.parse.urlencode(params))["result"]
        for v in res:
            if any(x.startswith("26.") for x in v.get("platformDependencies", {}).get("PAPER", [])):
                d = v["downloads"].get("PAPER") or {}
                if not d.get("downloadUrl"):
                    return external_jar(d.get("externalUrl") or "", v["name"])
                return d["downloadUrl"], v["name"]
    return None


def spigot_top(n):
    """SpigotMC's most downloaded resources (Spiget), updated in the last year for 1.21 or 26.x;
    paid ones are kept to be recorded as skipped."""
    out, page, since = [], 1, time.time() - SPIGOT_MAX_AGE
    fields = "id,name,downloads,premium,external,file,testedVersions,updateDate"
    while len(out) < n and page <= 100:
        res = pt.http_json(f"https://api.spiget.org/v2/resources?size=100&page={page}&sort=-downloads&fields={fields}")
        if not res:
            break
        for r in res:
            tested = r.get("testedVersions") or []
            if r.get("updateDate", 0) >= since and any(v.startswith(("1.21", "26.")) for v in tested):
                out.append({"source": "spigot", "id": str(r["id"]), "slug": str(r["id"]), "title": r["name"],
                            "downloads": r["downloads"], "premium": bool(r.get("premium")),
                            "external": bool(r.get("external")), "file": r.get("file") or {}})
        page += 1
    return out[:n]


def catalogue(n):
    """All three lists interleaved by rank; a plugin on several sites comes once per site, so one
    whose first source has no download is still pinned from another (pin keeps the first)."""
    lists = [hangar_top(n), pt.modrinth_top(n), spigot_top(n)]
    return [l[i] for i in range(max(len(l) for l in lists)) for l in lists if i < len(l)]


class Manual(Exception):
    """A plugin without a download an official API gives: recorded as "manual: <reason>"."""


def github_jar(url):
    """The jar asset of a GitHub release page's (or the latest) release, through the API."""
    m = re.match(r"https?://github\.com/([^/]+)/([^/#?]+)(?:/releases(?:/tag/([^/#?]+)|/latest)?)?/?$", url)
    if not m:
        raise Manual(f"external download page {url}")
    owner, repo, tag = m.groups()
    api = f"https://api.github.com/repos/{owner}/{repo}/releases/" + (f"tags/{tag}" if tag else "latest")
    headers = {"Accept": "application/vnd.github+json"}
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    try:
        rel = json.loads(HTTP(api, headers=headers))
    except Blocked:
        raise
    except Exception as e:  # noqa: BLE001 - no release through the API: fetched by hand
        raise Manual(f"no GitHub release of {owner}/{repo} ({e})") from e
    jars = [a for a in rel.get("assets", []) if a["name"].endswith(".jar")
            and not re.search(r"sources|javadoc|velocity|bungee|fabric|forge|neoforge|sponge", a["name"], re.I)]
    jars.sort(key=lambda a: (not re.search(r"paper|spigot|bukkit", a["name"], re.I), len(a["name"])))
    if not jars:
        raise Manual(f"GitHub release {owner}/{repo} {rel.get('tag_name')} has no Paper jar")
    return jars[0]["browser_download_url"], rel.get("tag_name") or ""


# Official download services that answer with the jar itself (no page, no challenge).
DIRECT = ("https://download.geysermc.org/v2/", "https://cdn.modrinth.com/data/")


def external_jar(url, version):
    """(url, version) of an external download link: a jar file of GitHub releases, Modrinth's CDN
    or an official download service, a GitHub release page (API) or a Modrinth project page
    (API); anything else (download pages, CurseForge without an API key, sites behind a
    challenge) raises Manual."""
    url = url.strip()
    m = re.match(r"https://modrinth\.com/(?:plugin|mod)/([^/?#]+)", url)
    if m:
        found = pt.resolve({"source": "modrinth", "id": m.group(1), "slug": m.group(1), "title": m.group(1)})
        if not found or not found[0]:
            raise Manual(f"no 26.x version of Modrinth project {m.group(1)}")
        return found[0], found[2]
    m = re.match(r"https://download\.geysermc\.org/v2/projects/([\w-]+)/versions/latest/builds/latest/downloads/(\w+)$", url)
    if m:
        build = pt.http_json(f"https://download.geysermc.org/v2/projects/{m.group(1)}/versions/latest/builds/latest")
        return (f"https://download.geysermc.org/v2/projects/{m.group(1)}/versions/{build['version']}/builds/"
                f"{build['build']}/downloads/{m.group(2)}", f"{build['version']}-b{build['build']}")
    if url.startswith(DIRECT) or re.match(r"https://github\.com/[^/]+/[^/]+/releases/download/[^?#]+\.jar$", url):
        return url.split("?")[0] if "cdn.modrinth.com" in url else url, version or \
            urllib.parse.unquote(url.split("?")[0].rsplit("/", 1)[-1]).removesuffix(".jar")
    return github_jar(url)


def resolve(entry):
    """(source, url, version) of a catalogue entry's newest 26.x jar; raises Manual or returns
    None when there is none."""
    if entry["source"] == "spigot":
        if entry["premium"]:
            raise Manual("paid: premium resource on SpigotMC")
        file = entry["file"]
        if entry["external"]:
            url, version = external_jar(file.get("externalUrl") or "", "")
        elif file.get("type") != ".jar":
            raise Manual(f"the SpigotMC download is a {file.get('type') or 'page'}, not a jar")
        else:
            url = f"https://cdn.spiget.org/file/spiget-resources/{entry['id']}.jar"
            version = ""
        if not version:
            version = pt.http_json(f"https://api.spiget.org/v2/resources/{entry['id']}/versions/latest").get("name", "")
        return f"spigot:{entry['id']}", url, version
    if entry["source"] == "hangar":
        found = hangar_jar(entry)
    else:
        found = pt.resolve(entry)
        found = found and (found[0], found[2])
    if not found or not found[0]:
        return None
    return f"{entry['source']}:{entry['id']}", found[0], found[1]


class Progress:
    """<out>/progress.json: what the pinning did so far."""

    def __init__(self, path, target):
        self.path, self.state = path, {"target": target, "pinned": 0, "downloaded": 0, "cached": 0,
                                       "skipped_paid": 0, "manual": 0, "failed": 0, "duplicates": 0,
                                       "remaining": target, "current": ""}

    def count(self, key, current=""):
        self.state[key] += 1
        self.state["current"] = current
        self.state["remaining"] = self.state["target"] - self.state["pinned"]
        with open(self.path + ".part", "w") as fh:
            json.dump(self.state, fh, indent=2)
        os.replace(self.path + ".part", self.path)


def pin(n, cache, old, progress, path):
    """Renews the lock at path with the n most downloaded plugins (saved after each plugin);
    old entries keep their jar when URL and version are the same."""
    entries = catalogue(n)
    pt.log(f"catalogue: {len(entries)} candidates for {n} plugins")
    lock, names, done = {}, set(), set()
    for entry in entries:
        if lock:
            plugin_lock.save(path + ".part", lock)
        if progress.state["pinned"] >= n:
            break
        title = entry["title"].strip()
        if pt.norm(title) in done:
            continue
        base = {"downloads": entry.get("downloads", 0)}
        try:
            got = resolve(entry)
            if got is None:
                progress.count("failed", title)
                pt.log(f"{title}: no 26.x download")
                continue
            source, url, version = got
            prev = plugin_lock.entry_for(old, title)
            if prev and prev.get("url") == url and prev.get("version") == version and prev.get("sha256"):
                pinned = dict(prev, source=source, version=prev.get("version") or version, **base)
                pinned.pop("skip", None)
            else:
                pinned = {"source": source, "url": url, "version": version, "sha256": "", **base}
            fresh = not pinned["sha256"] or not os.path.exists(cached_path(cache, title, pinned))
            if not pinned["sha256"]:
                fresh = store(cache, title, pinned)
            jar = cached_jar(cache, title, pinned)
        except (Manual, Blocked) as e:
            reason = str(e)
            if isinstance(e, Blocked):
                lock[title] = {"source": f"{entry['source']}:{entry['id']}", "skip": f"failed: {reason}", **base}
                progress.count("failed", title)
                continue
            paid = reason.startswith("paid")
            lock[title] = {"source": f"{entry['source']}:{entry['id']}", "skip": reason if paid else f"manual: {reason}",
                           **base}
            progress.count("skipped_paid" if paid else "manual", title)
            continue
        except Exception as e:  # noqa: BLE001 - one plugin that cannot be downloaded is recorded, not fatal
            lock[title] = {"source": f"{entry['source']}:{entry['id']}", "skip": f"failed: {e}", **base}
            progress.count("failed", title)
            pt.log(f"{title}: {e}")
            continue
        meta = pt.plugin_meta(jar)
        if meta is None or not meta["name"]:
            lock[title] = {"source": pinned["source"], "skip": "manual: no plugin.yml (not a Bukkit/Paper plugin jar)",
                           **base}
            progress.count("manual", title)
            continue
        key = pt.norm(meta["name"])
        if key in names:
            progress.count("duplicates", title)
            continue
        names.add(key)
        done.add(pt.norm(title))
        progress.state["pinned"] += 1
        lock[title] = dict(pinned, rank=progress.state["pinned"], plugin=meta["name"])
        progress.count("downloaded" if fresh else "cached", title)
    return lock


def store(cache, title, pinned):
    """Hashes and caches the jar of a new pin: copied from an earlier download of the same URL
    if there is one, else downloaded once. True when it was downloaded."""
    path = cached_path(cache, title, dict(pinned, sha256="0" * 16))
    if pinned.get("version") and os.path.exists(path):
        pinned["sha256"] = plugin_lock.sha256(path)
        return False
    src = legacy(pinned["url"])
    data = None if src else pt.http(pinned["url"])
    pinned["sha256"] = plugin_lock.sha256(src) if src else hashlib.sha256(data).hexdigest()
    path = cached_path(cache, title, pinned)
    if not os.path.exists(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if src:
            shutil.copyfile(src, path + ".part")
        else:
            with open(path + ".part", "wb") as fh:
                fh.write(data)
        os.replace(path + ".part", path)
    return data is not None


LEGACY = []  # folders of earlier plugin downloads by URL (the plugin test's cache), read only


def legacy(url):
    """An earlier download of url in the plugin test's cache (plugin_test.download's file name)."""
    name = re.sub(r"[^A-Za-z0-9._+-]", "_", urllib.parse.unquote(url.rsplit("/", 1)[-1].split("?")[0]))
    if not name.endswith(".jar"):
        name += ".jar"
    for folder in LEGACY:
        path = os.path.join(folder, f"{hashlib.sha1(url.encode()).hexdigest()[:10]}-{name}")
        if os.path.exists(path) and pt.plugin_meta(path) is not None:
            return path
    return None


# ---------------------------------------------------------------- scan list

def scan_list(cache, pinned_cache, lock):
    jars, failed = {}, 0
    for name, entry in plugin_lock.load(lock).items():
        if entry.get("skip"):
            continue
        try:
            jar = cached_jar(cache, name, entry)
        except Exception as e:  # noqa: BLE001 - a jar that is gone upstream is left out with its reason
            pt.log(f"{name}: {e}")
            failed += 1
            continue
        meta = pt.plugin_meta(jar)
        if meta and meta["name"] and pt.norm(meta["name"]) not in jars:
            jars[pt.norm(meta["name"])] = (meta["name"], jar)
    names = {pt.norm(t) for t, _ in jars.values()} | set(jars)
    for name, entry in plugin_lock.load(FIXED).items():
        if pt.norm(name) in names:
            continue
        try:
            if entry["source"] == "build":
                built = os.path.join(pinned_cache, "pinned", f"{entry['sha256'][:16]}-{name}-built.jar")
                if os.path.exists(built):
                    jars[pt.norm(name)] = (name, built)
                continue
            jars[pt.norm(name)] = (name, plugin_lock.jar(name, entry, pinned_cache, None))
        except Exception as e:  # noqa: BLE001
            pt.log(f"{name}: {e}")
    for title, jar in jars.values():
        print(f"{title.replace('=', '-').replace(',', ' ').replace('~', '-')}={jar}")
    pt.log(f"{len(jars)} plugin jars (pinned list and fixed set), {failed} pinned jars not available")


# ---------------------------------------------------------------- summary

def read_refs(path):
    refs = {}
    if path and os.path.exists(path):
        with open(path) as fh:
            for line in fh:
                if line.strip() and not line.startswith("#"):
                    p = line.rstrip("\n").split("\t")
                    refs[p[1]] = (int(p[0]), p[2] if len(p) > 2 else "")
    return refs


def read_gaps(path):
    """The references a check report (InternalsScan check's report.md) lists as missing."""
    gaps = {}
    if path and os.path.exists(path):
        with open(path) as fh:
            for line in fh:
                m = re.match(r"\| (\d+) \| `([^`]+)` \|", line)
                if m:
                    gaps[m.group(2)] = int(m.group(1))
    return gaps


def plugin_ranks(lock_path):
    """{normalized plugin.yml name or title: rank} of the pinned list."""
    ranks = {}
    for title, e in plugin_lock.load(lock_path).items():
        if not e.get("skip") and e.get("rank"):
            for name in (title, e.get("plugin") or ""):
                if name:
                    ranks[pt.norm(name)] = e["rank"]
    return ranks


def ref_ranks(refs_path, lock_path):
    """{ref: best rank of the plugins that use it}; plugins of the fixed set count as rank 0."""
    ranks, out = plugin_ranks(lock_path), {}
    if refs_path and os.path.exists(refs_path):
        with open(refs_path) as fh:
            for line in fh:
                if line.strip() and not line.startswith("#"):
                    p = line.rstrip("\n").split("\t")
                    names = [x.rstrip("~") for x in (p[2] if len(p) > 2 else "").split(",") if x]
                    out[p[1]] = min((ranks.get(pt.norm(x), 0) for x in names), default=0)
    return out


def band(rank):
    return f"top {TOP_BAND}" if rank <= TOP_BAND else f"rank {TOP_BAND + 1}+"


def order_gaps(args):
    """Rewrites the known gaps file: missing references added, lines grouped by rank band and
    ordered by the number of plugins that use them (a class line counts its members' users)."""
    head, gaps = [], {}
    with open(args.gaps) as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line.strip() or line.startswith("# Band:"):
                continue
            if line.startswith("#"):
                if not gaps:
                    head.append(line)
                continue
            key, reason = line.split("|", 1)
            gaps[key.strip()] = reason.strip()
    if args.missing and os.path.exists(args.missing):
        with open(args.missing) as fh:
            for line in fh:
                if line.strip():
                    gaps.setdefault(line.rstrip("\n").split("\t")[1], "open: not built yet")
    ranks, users = plugin_ranks(args.lock), {}
    with open(args.refs) as fh:
        for line in fh:
            if line.strip() and not line.startswith("#"):
                p = line.rstrip("\n").split("\t")
                key = p[1] if p[1] in gaps else "class " + p[1].split(" ")[1]
                if key in gaps:
                    names = [x.rstrip("~") for x in (p[2] if len(p) > 2 else "").split(",") if x]
                    users.setdefault(key, set()).update(pt.norm(x) for x in names)
    best = {k: min((ranks.get(x, 0) for x in users.get(k, ())), default=10**9) for k in gaps}
    order = sorted(gaps, key=lambda k: -len(users.get(k, ())))
    lines = head
    for title, inside in ((f"top {TOP_BAND}: used by a plugin ranked 1-{TOP_BAND} or of the fixed set (work on these first)",
                           lambda k: best[k] <= TOP_BAND),
                          (f"rank {TOP_BAND + 1}+: used only by lower ranked plugins (to see what they use)",
                           lambda k: TOP_BAND < best[k] < 10**9),
                          ("unreferenced: no scanned plugin uses it now", lambda k: best[k] == 10**9)):
        part = [f"{k} | {gaps[k]}" for k in order if inside(k)]
        if part:
            lines += ["", f"# Band: {title}"] + part
    with open(args.gaps, "w") as fh:
        fh.write("\n".join(lines) + "\n")
    pt.log(f"{args.gaps}: {len(gaps)} lines")


def api_gaps(report):
    """API findings in plugin count order. Literal returns can be intentional."""
    path = report and os.path.join(os.path.dirname(report), "api-gaps.tsv")
    if not path or not os.path.isfile(path):
        return {}
    with open(path) as fh:
        next(fh)
        return {(status, method): int(count) for count, method, status, *_ in
                (line.split("\t") for line in fh)}


def summary(args):
    """What changed since the last run: plugins, versions, references and gaps."""
    old = plugin_lock.load(args.old_lock) if args.old_lock and os.path.exists(args.old_lock) else {}
    new = plugin_lock.load(args.lock)
    live = lambda lock: {k: e for k, e in lock.items() if not e.get("skip")}  # noqa: E731
    o, n = live(old), live(new)
    added = sorted(set(n) - set(o), key=str.lower)
    dropped = sorted(set(o) - set(n), key=str.lower)
    updated = sorted((k for k in set(o) & set(n) if o[k]["sha256"] != n[k]["sha256"]), key=str.lower)
    old_refs, new_refs = read_refs(args.old_refs), read_refs(args.refs)
    new_ref_keys = sorted(set(new_refs) - set(old_refs), key=lambda r: -new_refs[r][0])
    old_gaps, new_gaps = read_gaps(args.old_report), read_gaps(args.report)
    previous, current = api_gaps(args.old_report), api_gaps(args.report)
    new_api = [f"{current[k]} {k[0]} `{k[1]}`" for k in current if k not in previous]
    gone_api = [f"{previous[k]} {k[0]} `{k[1]}`" for k in previous if k not in current]
    missing_api = any(k[0] in ("missing", "partial") and k not in previous for k in current)
    rank = ref_ranks(args.refs, args.lock)
    opened = sorted(set(new_gaps) - set(old_gaps), key=lambda r: -new_gaps[r])
    opened_top = [r for r in opened if rank.get(r, 0) <= TOP_BAND]
    opened_low = [r for r in opened if rank.get(r, 0) > TOP_BAND]
    closed = sorted(set(old_gaps) - set(new_gaps), key=lambda r: -old_gaps[r])
    missing = []
    if args.missing and os.path.exists(args.missing):
        with open(args.missing) as fh:
            missing = [line.rstrip("\n").split("\t") for line in fh if line.strip()]
    missing_top = [m for m in missing if rank.get(m[1], 0) <= TOP_BAND]
    progress = {}
    if args.progress and os.path.exists(args.progress):
        with open(args.progress) as fh:
            progress = json.load(fh)
    skipped = lambda kind: sum(1 for e in new.values() if str(e.get("skip", "")).startswith(kind))  # noqa: E731
    lines = [f"# Plugin index update {time.strftime('%Y-%m-%d')}", "",
             f"Pinned plugins: {len(n)} (last run {len(o)}); skipped: {skipped('paid')} paid, "
             f"{skipped('manual')} manual, {skipped('failed')} failed.",
             f"Downloads: {progress.get('downloaded', 0)} new jars, {progress.get('cached', 0)} from the cache.",
             f"Plugins: {len(added)} new, {len(updated)} new versions, {len(dropped)} dropped.",
             f"API calls to review: {len(current)}, {len(new_api)} new, {len(gone_api)} no longer flagged.",
             f"References: {len(new_refs)} (last run {len(old_refs)}), {len(new_ref_keys)} new.",
             f"Gaps: {len(new_gaps)} (last run {len(old_gaps)}): {len(opened)} new, {len(closed)} closed; "
             f"{len(missing)} missing and not in scripts/internals-gaps.txt.",
             f"Top {TOP_BAND} (action items): {len(opened_top)} new gaps, {len(missing_top)} missing; "
             f"rank {TOP_BAND + 1}+ (info): {len(opened_low)} new gaps, {len(missing) - len(missing_top)} missing.", ""]
    sections = (("New plugins", added),
                ("New versions", [f"{k} {o[k].get('version')} -> {n[k].get('version')}" for k in updated]),
                ("Dropped plugins", dropped),
                ("New API findings by plugin count", new_api),
                ("API findings no longer flagged", gone_api),
                (f"New gaps, top {TOP_BAND}", [f"{new_gaps[r]} `{r}`" for r in opened_top]),
                (f"New gaps, rank {TOP_BAND + 1}+", [f"{new_gaps[r]} `{r}`" for r in opened_low]),
                ("Closed gaps", [f"{old_gaps[r]} `{r}`" for r in closed]),
                ("Missing and not a known gap", [f"{c} `{r}` ({band(rank.get(r, 0))})" for c, r, *_ in missing]),
                ("New references", [f"{new_refs[r][0]} `{r}`" for r in new_ref_keys]))
    for title, items in sections:
        if items:
            lines += [f"## {title}", ""] + [f"- {x}" for x in items[:100]]
            lines += [f"- ... and {len(items) - 100} more"] if len(items) > 100 else []
            lines += [""]
    text = "\n".join(lines)
    with open(os.path.join(args.out, "summary.md"), "w") as fh:
        fh.write(text)
    with open(os.path.join(args.out, "signals.tsv"), "w") as fh:
        if added or updated or dropped or new_ref_keys or opened or closed or missing or new_api or gone_api:
            digest = hashlib.sha256("\n".join(added + updated + dropped + new_ref_keys + opened + closed + new_api + gone_api).encode())
            head = (f"{len(added)} new plugins, {len(updated)} new versions, {len(dropped)} dropped, "
                    f"{len(opened_top)} new top {TOP_BAND} gaps, {len(opened_low)} new rank {TOP_BAND + 1}+ gaps, "
                    f"{len(closed)} closed gaps, {len(new_api)} new API findings")
            body = "\\n".join(lines[2:9] + [x for t, items in sections[:8] for x in [f"{t}: " + ", ".join(
                str(i) for i in items[:15])] if items])
            fh.write(f"{'warn' if opened_top or missing_top or missing_api else 'info'}\tplugin-index:{digest.hexdigest()[:12]}\t"
                     f"Plugin index: {head}\t{body}\n")
    print(text)


def clean(args, cache):
    """Deletes cached jars that are not in the pinned list (old versions, plugins that dropped
    out); keeps <cache>/manual/. Fails when the cache is larger than --max-mb."""
    keep = {os.path.abspath(cached_path(cache, k, e)) for k, e in plugin_lock.load(args.lock).items()
            if not e.get("skip")}
    freed = total = 0
    for root, _, files in os.walk(cache):
        for f in files:
            path = os.path.abspath(os.path.join(root, f))
            size = os.path.getsize(path)
            if path in keep or os.path.relpath(path, cache).startswith("manual" + os.sep):
                total += size
                continue
            os.remove(path)
            freed += size
    pt.log(f"plugin cache {cache}: {total / 2**20:.0f} MiB kept, {freed / 2**20:.0f} MiB freed")
    if total > args.max_mb * 2**20:
        pt.log(f"plugin cache {cache} is {total / 2**20:.0f} MiB, more than the cap of {args.max_mb} MiB")
        return 3
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", required=True, help="the layer's download cache (fixed set)")
    ap.add_argument("--out", required=True)
    ap.add_argument("--pin", type=int, default=0, help="renew the lock with the N most downloaded plugins")
    ap.add_argument("--lock", default=LOCK, help="the pinned list (default scripts/internals-plugins.lock.json)")
    ap.add_argument("--summary", action="store_true", help="<out>/summary.md and signals.tsv of what changed")
    ap.add_argument("--old-lock", default="")
    ap.add_argument("--old-refs", default="")
    ap.add_argument("--old-report", default="")
    ap.add_argument("--refs", default="")
    ap.add_argument("--report", default="")
    ap.add_argument("--missing", default="")
    ap.add_argument("--progress", default="")
    ap.add_argument("--order-gaps", action="store_true", help="rewrite --gaps from --refs and --missing")
    ap.add_argument("--gaps", default=GAPS, help="the known gaps file (default scripts/internals-gaps.txt)")
    ap.add_argument("--clean", action="store_true", help="delete cached jars that are not pinned")
    ap.add_argument("--max-mb", type=int, default=4096, help="cap of the plugin cache for --clean")
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    if args.summary:
        summary(args)
        return 0
    if args.order_gaps:
        order_gaps(args)
        return 0
    cache = plugin_cache()
    if args.clean:
        return clean(args, cache)
    pt.http = HTTP
    if args.pin:
        LEGACY.append(os.path.join(args.cache, "plugin-test"))
        progress = Progress(os.path.join(args.out, "progress.json"), args.pin)
        old = plugin_lock.load(args.lock) if os.path.exists(args.lock) else {}
        lock = pin(args.pin, cache, old, progress, args.lock)
        plugin_lock.save(args.lock, lock)
        if os.path.exists(args.lock + ".part"):
            os.remove(args.lock + ".part")
        pt.log(f"pinned: {json.dumps(progress.state)}")
        return 0
    scan_list(cache, args.cache, args.lock)
    return 0


if __name__ == "__main__":
    sys.exit(main())
