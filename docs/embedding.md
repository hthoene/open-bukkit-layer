# Embedding in other languages

The layer is a native library behind a plain C interface, so a server written in any language
with a C foreign function interface can host it. `embedding/` has what such a server needs:

| Path | What |
|---|---|
| `embedding/include/soulshale.h` | The C header of the interface, generated from its definition (never edit it) |
| `embedding/go/` | Go: package `openbukkit` on cgo, example host |
| `embedding/csharp/` | C# (.NET 10): `OpenBukkit` on ClangSharp's P/Invoke bindings, example host |
| `embedding/java/` | Java (FFM, Java 25+): `org.openbukkit.embed` on jextract's bindings, example host |
| `embedding/python/` | Python: `openbukkit_host` on cffi (ABI mode), example host |
| `embedding/typescript/` | TypeScript (Node 22.18+): `openbukkit-host.ts` on koffi, example host |
| `embedding/hello/hello.c` | A minimal plugin library the example hosts load |
| `embedding/conformance/` | The host conformance plugin (C), generated from the interface definition (see [Conformance test](#conformance-test)) |
| `embedding/generate.py` | The Python and TypeScript generators |
| `embedding/abi/` | The released layout of the interface: records, fields, offsets, functions, constants and versions |

The bindings are generated, not committed: `scripts/embedding.sh` generates them for every
language from the header with that language's standard tool, builds `hello.c` and runs each
example host against it (load, enable, disable), then runs the conformance plugin against each
host. The full check (`scripts/check.sh`) runs it,
and the quick check fails when the header differs from the interface definition, so neither
the header nor the bindings can go stale. The script names the tools it needs in its header.

The interface only changes in backward-compatible ways, so a host built against it keeps working
with newer layer versions: new versions add functions at the end of a table, fields at the end of
a record and new constants; nothing is removed, reordered or changes its signature, layout or
value. `scripts/bindgen.sh` records additions in `embedding/abi/`, and the quick check fails on
any removal or change against it.

## What a host does

Every language does the same five things; the wrappers do the first three for you.

1. **Open the library** (`plugins/openbukkit/native/<target>/`), call its exported
   `soulshale_plugin_abi()` and check that the returned `SoulPluginInfo` has `abi_major` 1.
2. **Hand it the root table** (`SoulHostRoot`): `interface` returns the table of an interface by
   name and major version (`soulshale.players` 1, at least minor `min_minor`) or null,
   `log` prints the plugin's messages, `last_error` tells the reason of this thread's last failed
   call.
3. **Run the hooks**: `load(root, plugin_id)` once, `enable(ctx)` after the worlds exist,
   `disable(ctx)` at shutdown. The library stays loaded until the process ends.
4. **Implement the interface tables** the layer asks for. Each table is a record that starts
   with `size`, `major` and `minor`, followed by function pointers to your callbacks: the
   worlds, players, blocks, entities, events and scheduler of your server. What the layer
   needs first and which events matter most is in [Host the layer](hosting.md); every function
   and what it buys in the [capability matrix](capabilities.md).
5. **Keep the memory rules**: a `SoulStr` the plugin passes is borrowed for the call (copy it);
   a string result goes into the caller's `SoulStrBuf` (set `len`; when it does not fit, answer
   `SOUL_STATUS_BUFFER_TOO_SMALL` with the needed `len`); your tables and callbacks stay valid
   while the plugin may call them. Every function returns a `SoulStatus`; `last_error` answers
   `SOUL_STATUS_NOT_FOUND` after a successful call and a message after a failed one, per
   thread. A table you hand out has every slot filled: what you do not implement answers
   `SOUL_STATUS_UNSUPPORTED` (each wrapper's `provide` fills the empty slots for you).

The layer calls `[global]` functions from its own Java threads. Callbacks must be safe to call
from any thread, and an exception or panic must never cross the C boundary: catch it and
return an error status.

## Examples

Each example host offers `soulshale.lifecycle` with one function (`data_dir`), loads a plugin
library and runs its hooks. Run them all with `scripts/embedding.sh`; the lines below show the
interesting part of each.

**Go** (`go run ./example <library>` in `embedding/go`). cgo reads the header; tables live in C
memory and point at `//export` functions, Go memory never goes to the plugin.

```go
//export exampleDataDir
func exampleDataDir(plugin C.SoulPluginId, out *C.SoulStrBuf) C.SoulStatus {
	return C.SoulStatus(openbukkit.WriteText(unsafe.Pointer(out), "plugins/hello/"))
}

host := openbukkit.NewHost(func(plugin, level uint32, message string) { fmt.Println(message) })
host.Provide(C.SOUL_LIFECYCLE_NAME, C.SOUL_LIFECYCLE_MAJOR, 0, unsafe.Pointer(C.example_lifecycle()))
plugin, err := openbukkit.Open(path)
err = plugin.Load(host, 1)
```

**C#** (`dotnet run --project Example <library>` in `embedding/csharp`). Callbacks are static
`[UnmanagedCallersOnly]` methods; tables live in native memory owned by the `Host`.

```csharp
using var host = new Host((plugin, level, message) => Console.WriteLine(message));
var lifecycle = host.Table<SoulLifecycle>();
lifecycle->major = SOUL_LIFECYCLE_MAJOR;
lifecycle->data_dir = &DataDir;
host.Provide("soulshale.lifecycle", SOUL_LIFECYCLE_MAJOR, 0, lifecycle);
var plugin = Plugin.Open(path);
plugin.Load(host, 1);

[UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
static int DataDir(uint plugin, SoulStrBuf* output) => Host.WriteText(output, "plugins/hello/");
```

**Java** (`org.openbukkit.embed.Example`, run with `--enable-native-access=ALL-UNNAMED`).
Callbacks are upcall stubs in the host's arena. The layer starts a Java virtual machine of its
own, and a process can only have one: a host that runs on the JVM itself can load other plugin
libraries this way, but not yet the layer.

```java
try (Host host = new Host((plugin, level, message) -> System.out.println(message))) {
    MemorySegment lifecycle = host.table(SoulLifecycle.layout());
    SoulLifecycle.major(lifecycle, (short) soulshale_h.SOUL_LIFECYCLE_MAJOR());
    SoulLifecycle.data_dir(lifecycle, SoulLifecycle.data_dir.allocate(
            (plugin, out) -> Host.writeText(out, "plugins/hello/"), host.arena()));
    host.provide("soulshale.lifecycle", (short) 1, (short) 0, lifecycle);
    Plugin.open(Path.of(path)).load(host, 1);
}
```

**Python** (`python3 example.py <library>` in `embedding/python`). cffi in ABI mode needs no C
compiler at run time; the `Host` keeps its callbacks alive.

```python
host = Host(log=lambda plugin, level, message: print(message))
life = host.table("SoulLifecycle", 1, 0)
life.data_dir = host.callback(
    "SoulLifecycle", "data_dir", lambda plugin, out: write_text(out, "plugins/hello/"), 1)
host.provide(c.SOUL_LIFECYCLE_NAME, 1, life)
Plugin.open(path).load(host, 1)
```

**TypeScript** (`node example.ts <library>` in `embedding/typescript`, after `npm ci`).
Callbacks run on the JavaScript thread: a call from another thread waits until the event loop
runs, so keep the event loop free while the layer's threads may call back.

```ts
const host = new Host((plugin, level, message) => console.log(message));
const lifecycle = host.table('SoulLifecycle', {
  major: abi.SOUL_LIFECYCLE_MAJOR,
  minor: 0,
  data_dir: host.callback('SoulLifecycle_data_dirFn', (plugin: number, out: unknown) => writeText(out, 'plugins/hello/')),
});
host.provide(abi.SOUL_LIFECYCLE_NAME, abi.SOUL_LIFECYCLE_MAJOR, 0, lifecycle);
Plugin.open(path).load(host, 1);
```

C and C++ servers include `embedding/include/soulshale.h` directly; Rust servers use the
`soulshale-abi` and `soulshale-plugin-host` crates (see [Host the layer](hosting.md)).

## Conformance test

`embedding/conformance/` is a plugin library that checks the host side of the interface: it
calls every function of every interface the host offers and checks the rules no type expresses.
Its cases are generated from the interface definition, like the header, so a new function
always has one. Run it on a throwaway server: the calls have real effects (time, weather, blocks
near 0 64 0, server settings, a world named `conformance`).

What it checks, for every function in several modes (valid-looking arguments with a real world,
block, item and key where the host lists them; edge values; invalid UTF-8; a world handle and an
item stack the host never handed out; a buffer of capacity 0; `[global]` functions from other
threads; context functions with the context of an earlier callback and in a task of the global
owner on a world's subject):

- every status is one of the interface and never `PANICKED`; handles the host never handed out
  are refused; a stale context answers `WRONG_PHASE`, a context that does not own the subject
  `WRONG_OWNER`;
- `last_error` answers `NOT_FOUND` after a success and a message after a failure; a string that
  does not fit answers `BUFFER_TOO_SMALL` with the needed length; nothing is written past a
  buffer or a result record;
- user data: never dropped for a refused call, at most once otherwise, exactly once after the
  plugin cancelled or removed what held it, and never used after its drop;
- list and byte sinks may call back into the host (the plugin calls the same function again from
  the first element); a call that does not return within 30 seconds fails the run;
- the root table: unknown names, a higher major or minor give no table; every slot of a table
  is filled.

**Run it.** Build the library for your host's target triple and load it as a plugin:

```sh
cc -std=c11 -shared -fPIC -pthread -I embedding/include -DSOUL_TARGET='"x86_64-unknown-linux-gnu"' \
    -o libsoulshale_host_conformance.so embedding/conformance/conformance.c
```

`SOULSHALE_CONFORMANCE_OUT` names the report file (else `conformance-report.txt` in the
plugin's data folder). The plugin runs its cases in `load`, in `enable` and in two tasks it
schedules (on the global owner and on the owner of the first listed world); then it writes
`tasks finished`. Stop the server: `disable` writes the summary and the verdict. A host that
loads plugins from `plugins/<id>/` with a `plugin.toml` can let `scripts/conformance-test.sh` do
all of this (`EULA=true SERVER_CMD=<command that starts your server> scripts/conformance-test.sh
--declared <file>`).

**Declare what you do not offer.** A function the host does not offer (no table for its
interface, a table of an older minor, or `SOUL_STATUS_UNSUPPORTED`) fails the run unless the
declaration names it. `SOULSHALE_CONFORMANCE_DECLARED` names the declaration files (separated
like `PATH`): one `interface.function` per line, `interface.*` for a whole interface, `#` starts
a comment, and `!threads` when the host cannot take `[global]` calls from other threads while a
callback of the plugin runs (the thread cases are then skipped). A declared function that does
answer fails the run too, so the declaration stays true. `embedding/examples-declared.txt` is the
declaration of the example hosts.

**Read the report.** One line per call (`call <phase> <mode> <interface>.<function> <status>`),
one per finding (`FAIL <phase> <mode> <interface>.<function>: <reason>`), notes on what could not
run (`note: ...`), then one line per function (`function <name> <tier> implemented|unsupported|absent
calls <n> violations <n>`), the counts per tier and the summary. The last line is the verdict:
`verdict: pass` or `verdict: FAIL (<n> violations)`.
