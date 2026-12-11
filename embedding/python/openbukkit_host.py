"""A thin host for plugin libraries of the C plugin interface (the Open Bukkit Layer or any
other), on the cffi bindings that ../generate.py writes into `generated/`.

A host opens the library, hands it the root table, then runs its hooks:

    host = Host(log=print_log)
    host.provide(soulshale_constants.SOUL_LIFECYCLE_NAME, 1, lifecycle_table)
    plugin = Plugin.open("libhello.so")
    plugin.load(host, plugin_id=1)
    plugin.enable(ctx)
    plugin.disable(ctx)

Memory: what the host passes stays owned by the host and must stay alive while the plugin may
use it (`Host` keeps its tables and callbacks); strings coming from the plugin are borrowed for
the call and copied by `text`. The library stays loaded until the process ends.
"""
# SPDX-License-Identifier: Apache-2.0
import threading

from generated import soulshale_constants as c
from generated._soulshale_cffi import ffi

ABI_MAJOR = 1
OK = c.SOUL_STATUS_OK
ERROR = c.SOUL_STATUS_ERROR
NOT_FOUND = c.SOUL_STATUS_NOT_FOUND
BUFFER_TOO_SMALL = c.SOUL_STATUS_BUFFER_TOO_SMALL


def text(s):
    """A `SoulStr` the plugin passed, copied into a Python string."""
    return ffi.unpack(ffi.cast("char *", s.ptr), s.len).decode("utf-8") if s.len else ""


def write_text(out, value):
    """Writes a string into the plugin's `SoulStrBuf`; `BUFFER_TOO_SMALL` (with the needed
    length) when it does not fit."""
    data = value.encode("utf-8")
    out.len = len(data)
    if len(data) > out.cap:
        return BUFFER_TOO_SMALL
    ffi.memmove(out.ptr, data, len(data))
    return OK


class Host:
    """The root table (`SoulHostRoot`) and the interface tables a host offers."""

    def __init__(self, log, abi_minor=0):
        self._log = log
        self._tables = {}
        self._keep = []
        self._errors = threading.local()
        self.root = ffi.new("SoulHostRoot *")
        self.root.size = ffi.sizeof("SoulHostRoot")
        self.root.abi_major = ABI_MAJOR
        self.root.abi_minor = abi_minor
        self.root.interface = self.callback("SoulHostRoot", "interface", self._interface, ffi.NULL)
        self.root.log = self.callback("SoulHostRoot", "log", self._on_log, None)
        self.root.last_error = self.callback("SoulHostRoot", "last_error", self._last_error, ERROR)

    def callback(self, record, field, fn, on_error):
        """A C function pointer for field `field` of record `record`, kept alive by the host. An
        exception in `fn` returns `on_error` to the plugin (and is printed)."""
        kind = dict(ffi.typeof(record).fields)[field].type
        cb = ffi.callback(kind, fn, error=on_error) if on_error is not None else ffi.callback(kind, fn)
        self._keep.append(cb)
        return cb

    def table(self, record, major, minor):
        """A new, zeroed interface table with its header (`size`, `major`, `minor`) set."""
        t = ffi.new(f"{record} *")
        t.size, t.major, t.minor = ffi.sizeof(record), major, minor
        self._keep.append(t)
        return t

    def provide(self, name, major, table):
        """Offers an interface table under its name and major version."""
        self._tables[(name, major)] = table

    def fail(self, message, status=ERROR):
        """Records this thread's last error for `last_error` and returns `status`."""
        self._errors.message = message
        return status

    def _interface(self, plugin, name, major, min_minor, minor_out):
        table = self._tables.get((text(name), major))
        if table is None or table.minor < min_minor:
            return ffi.NULL
        if minor_out != ffi.NULL:
            minor_out[0] = table.minor
        return table

    def _on_log(self, plugin, level, message):
        self._log(plugin, level, text(message))

    def _last_error(self, out):
        message = getattr(self._errors, "message", None)
        return NOT_FOUND if message is None else write_text(out, message)


class Plugin:
    """A loaded plugin library and its `SoulPluginInfo`."""

    def __init__(self, library, info):
        self._library = library
        self.info = info
        self._host = None

    @classmethod
    def open(cls, path):
        library = ffi.dlopen(path)
        info = library.soulshale_plugin_abi()
        if info == ffi.NULL or info.abi_major != ABI_MAJOR:
            raise RuntimeError(f"{path}: not a plugin library of ABI {ABI_MAJOR}")
        return cls(library, info)

    def load(self, host, plugin_id):
        self._host = host
        return self._check("load", self.info.load(host.root, plugin_id))

    def enable(self, ctx=ffi.NULL):
        return self._check("enable", self.info.enable(ctx))

    def disable(self, ctx=ffi.NULL):
        return self._check("disable", self.info.disable(ctx))

    def _check(self, hook, status):
        if status != OK:
            raise RuntimeError(f"the plugin's {hook} failed with status {status}")
        return status
