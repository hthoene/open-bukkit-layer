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
the call and copied by `text`. The library stays loaded until the process ends, as the server
keeps plugin libraries (see `_keep_loaded`).
"""
# SPDX-License-Identifier: Apache-2.0
import ctypes
import threading

from generated import soulshale_constants as c
from generated._soulshale_cffi import ffi

ABI_MAJOR = 1
OK = c.SOUL_STATUS_OK
ERROR = c.SOUL_STATUS_ERROR
NOT_FOUND = c.SOUL_STATUS_NOT_FOUND
UNSUPPORTED = c.SOUL_STATUS_UNSUPPORTED
BUFFER_TOO_SMALL = c.SOUL_STATUS_BUFFER_TOO_SMALL


def text(s):
    """A `SoulStr` the plugin passed, copied into a Python string (invalid UTF-8 replaced)."""
    return ffi.unpack(ffi.cast("char *", s.ptr), s.len).decode("utf-8", "replace") if s.len else ""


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
        self.root.interface = self._keep_alive("SoulHostRoot", "interface", self._interface, ffi.NULL)
        self.root.log = self._keep_alive("SoulHostRoot", "log", self._on_log, None)
        self.root.last_error = self._keep_alive("SoulHostRoot", "last_error", self._last_error, ERROR)
        # Stands in for every function a table leaves out (see `provide`). It ignores its
        # arguments, which is safe for every C calling convention of the supported targets: the
        # caller passes and removes them, and every interface function returns its status the
        # same way.
        self._unsupported = ffi.callback(
            "int32_t(void)", lambda: self.fail("not implemented by this host", UNSUPPORTED), error=ERROR)

    def _keep_alive(self, record, field, fn, on_error):
        kind = dict(ffi.typeof(record).fields)[field].type
        cb = ffi.callback(kind, fn, error=on_error) if on_error is not None else ffi.callback(kind, fn)
        self._keep.append(cb)
        return cb

    def callback(self, record, field, fn, on_error):
        """A C function pointer for function `field` of interface table `record`, kept alive by
        the host. Each call sets this thread's last error: none after OK, the message of `fail`
        or the status otherwise. An exception in `fn` returns `on_error` to the plugin (and is
        printed)."""
        def call(*args):
            self._errors.message = None
            status = fn(*args)
            if status != OK and self._errors.message is None:
                self._errors.message = "the buffer is too small" if status == BUFFER_TOO_SMALL else f"failed with status {status}"
            return status
        return self._keep_alive(record, field, call, on_error)

    def table(self, record, major, minor):
        """A new, zeroed interface table with its header (`size`, `major`, `minor`) set."""
        t = ffi.new(f"{record} *")
        t.size, t.major, t.minor = ffi.sizeof(record), major, minor
        self._keep.append(t)
        return t

    def provide(self, name, major, table):
        """Offers an interface table under its name and major version. Every function the
        table leaves null answers UNSUPPORTED."""
        for field, kind in ffi.typeof(table[0]).fields:
            if kind.type.kind == "function" or (kind.type.kind == "pointer" and kind.type.item.kind == "function"):
                if getattr(table, field) == ffi.NULL:
                    setattr(table, field, ffi.cast(kind.type, self._unsupported))
        self._tables[(name, major)] = table

    def fail(self, message, status=ERROR):
        """Records this thread's last error for `last_error` and returns `status` (a callback
        that returns OK clears it)."""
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


def _keep_loaded(path):
    """Opens the library at `path` once more and never closes it: cffi closes a library when its
    object is collected, at the latest while the interpreter exits, and threads the plugin started
    may still run its code then. ctypes never closes what it opened."""
    ctypes.CDLL(path)


class Plugin:
    """A loaded plugin library and its `SoulPluginInfo`."""

    def __init__(self, library, info):
        self._library = library
        self.info = info
        self._host = None

    @classmethod
    def open(cls, path):
        library = ffi.dlopen(path)
        _keep_loaded(path)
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
