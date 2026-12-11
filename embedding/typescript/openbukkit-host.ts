// A thin host for plugin libraries of the C plugin interface (the Open Bukkit Layer or any
// other), on the koffi bindings that ../generate.py writes into generated/.
//
// Memory: what the host passes stays owned by the host and alive while the plugin may use it
// (Host keeps its tables and callbacks until close()); strings from the plugin are borrowed for
// the call and copied by text(). Callbacks run on the JavaScript thread: a plugin that calls
// from another thread waits until the event loop runs. The library stays loaded.
// SPDX-License-Identifier: Apache-2.0
import koffi from 'koffi';
import * as abi from './generated/soulshale.ts';

export const ABI_MAJOR = 1;

/** A SoulStr the plugin passed, copied into a string. */
export function text(s: { ptr: unknown; len: number | bigint }): string {
  const len = Number(s.len);
  return len === 0 ? '' : Buffer.from(koffi.view(s.ptr, len)).toString('utf8');
}

/** Writes a string into the plugin's SoulStrBuf; BUFFER_TOO_SMALL (with the needed length)
 * when it does not fit. */
export function writeText(out: unknown, value: string): number {
  const buf = koffi.decode(out, 'SoulStrBuf');
  const data = Buffer.from(value, 'utf8');
  buf.len = data.length;
  koffi.encode(out, 'SoulStrBuf', buf);
  if (data.length > Number(buf.cap)) return abi.SOUL_STATUS_BUFFER_TOO_SMALL;
  if (data.length > 0) koffi.encode(buf.ptr, koffi.array('uint8_t', data.length), Array.from(data));
  return abi.SOUL_STATUS_OK;
}

/** The root table (SoulHostRoot) and the interface tables a host offers. */
export class Host {
  readonly root: unknown;
  private readonly tables = new Map<string, { ptr: unknown; minor: number }>();
  private readonly callbacks: bigint[] = [];
  private readonly memory: unknown[] = [];
  private lastError: string | undefined;

  constructor(log: (plugin: number, level: number, message: string) => void, abiMinor = 0) {
    this.root = this.table('SoulHostRoot', {
      abi_major: ABI_MAJOR,
      abi_minor: abiMinor,
      interface: this.callback('SoulHostRoot_interfaceFn', (plugin: number, name: never, major: number, minMinor: number, minorOut: unknown) => {
        const t = this.tables.get(`${text(name)}/${major}`);
        if (t === undefined || t.minor < minMinor) return null;
        if (minorOut !== null) koffi.encode(minorOut, 'uint16_t', t.minor);
        return t.ptr;
      }),
      log: this.callback('SoulHostRoot_logFn', (plugin: number, level: number, message: never) => log(plugin, level, text(message))),
      last_error: this.callback('SoulHostRoot_last_errorFn', (out: unknown) =>
        this.lastError === undefined ? abi.SOUL_STATUS_NOT_FOUND : writeText(out, this.lastError)),
    });
  }

  /** A C function pointer of prototype `proto` (a callback type of the bindings), kept until close(). */
  callback(proto: string, fn: (...args: never[]) => unknown): bigint {
    const ptr = koffi.register(fn, koffi.pointer(proto));
    this.callbacks.push(ptr);
    return ptr;
  }

  /** A record in native memory with its `size` set; kept until close(). */
  table(record: string, fields: Record<string, unknown>): unknown {
    const ptr = koffi.alloc(record, 1);
    koffi.encode(ptr, record, { size: koffi.sizeof(record), ...fields });
    this.memory.push(ptr);
    return ptr;
  }

  /** Offers an interface table (from table()) under its name and major version. */
  provide(name: string, major: number, minor: number, table: unknown): void {
    this.tables.set(`${name}/${major}`, { ptr: table, minor });
  }

  /** Records the last error for last_error and returns `status`. */
  fail(message: string, status: number = abi.SOUL_STATUS_ERROR): number {
    this.lastError = message;
    return status;
  }

  /** Releases the callbacks and tables; only after the plugin stopped. */
  close(): void {
    this.callbacks.splice(0).forEach((cb) => koffi.unregister(cb));
    this.memory.splice(0).forEach((ptr) => koffi.free(ptr));
  }
}

/** A loaded plugin library and its SoulPluginInfo. */
export class Plugin {
  readonly info: Record<string, any>;

  private constructor(info: Record<string, any>) {
    this.info = info;
  }

  static open(path: string): Plugin {
    const lib = koffi.load(path);
    const entry = lib.func('soulshale_plugin_abi', 'SoulPluginInfo *', []);
    const ptr = entry();
    const info = ptr === null ? null : koffi.decode(ptr, 'SoulPluginInfo');
    if (info === null || info.abi_major !== ABI_MAJOR) {
      throw new Error(`${path}: not a plugin library of ABI ${ABI_MAJOR}`);
    }
    return new Plugin(info);
  }

  load(host: Host, pluginId: number): void {
    this.check('load', koffi.call(this.info.load, 'SoulLoadFn', host.root, pluginId));
  }

  enable(ctx: unknown = null): void {
    this.check('enable', koffi.call(this.info.enable, 'SoulLifecycleFn', ctx));
  }

  disable(ctx: unknown = null): void {
    this.check('disable', koffi.call(this.info.disable, 'SoulLifecycleFn', ctx));
  }

  private check(hook: string, status: number): void {
    if (status !== abi.SOUL_STATUS_OK) throw new Error(`the plugin's ${hook} failed with status ${status}`);
  }
}
