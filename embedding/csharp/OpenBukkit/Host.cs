// A thin host for plugin libraries of the C plugin interface (the Open Bukkit Layer or any
// other), on the ClangSharp bindings of soulshale.h (namespace OpenBukkit.Native).
//
// Memory: the root table and the interface tables live in native memory (Host.Table) and stay
// valid until Host.Dispose; strings from the plugin are borrowed for the call and copied by
// Host.Text. Callbacks are static [UnmanagedCallersOnly] methods. The library stays loaded.
// SPDX-License-Identifier: Apache-2.0
using System.Collections.Concurrent;
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using System.Text;
using OpenBukkit.Native;
using static OpenBukkit.Native.SoulNative;

namespace OpenBukkit;

/// <summary>The root table (SoulHostRoot) and the interface tables a host offers.</summary>
public sealed unsafe class Host : IDisposable
{
    public const ushort AbiMajor = 1;

    private static readonly ConcurrentDictionary<uint, Host> Hosts = new();
    [ThreadStatic] private static string? lastError;

    private readonly Action<uint, uint, string> log;
    private readonly ConcurrentDictionary<(string, ushort), (nint Table, ushort Minor)> tables = new();
    private readonly List<nint> memory = [];

    /// <summary>Creates the root table; <paramref name="log"/> receives the plugins' messages.</summary>
    public Host(Action<uint, uint, string> log, ushort abiMinor = 0)
    {
        this.log = log;
        Root = Table<SoulHostRoot>();
        Root->abi_major = AbiMajor;
        Root->abi_minor = abiMinor;
        Root->@interface = &OnInterface;
        Root->log = &OnLog;
        Root->last_error = &OnLastError;
    }

    public SoulHostRoot* Root { get; }

    /// <summary>A zeroed record in native memory with its leading <c>size</c> field set, freed by Dispose.</summary>
    public T* Table<T>()
        where T : unmanaged
    {
        var table = (T*)NativeMemory.AllocZeroed((nuint)sizeof(T));
        *(uint*)table = (uint)sizeof(T);
        memory.Add((nint)table);
        return table;
    }

    /// <summary>
    /// Offers an interface table under its name and major version. Every function the table
    /// leaves null answers SOUL_STATUS_UNSUPPORTED.
    /// </summary>
    public void Provide(string name, ushort major, ushort minor, void* table)
    {
        var bytes = (byte*)table;
        var size = *(uint*)bytes;
        for (var at = 8; at + sizeof(nint) <= size; at += sizeof(nint))
        {
            if (*(nint*)(bytes + at) == 0)
            {
                *(nint*)(bytes + at) = (nint)(delegate* unmanaged[Cdecl]<int>)&Unsupported;
            }
        }

        tables[(name, major)] = ((nint)table, minor);
    }

    /// <summary>Records this thread's last error for last_error and returns SOUL_STATUS_ERROR.</summary>
    public static int Fail(string message)
    {
        lastError = message;
        return SOUL_STATUS_ERROR;
    }

    /// <summary>Clears this thread's last error (last_error answers NOT_FOUND after a successful call) and returns SOUL_STATUS_OK.</summary>
    public static int Ok()
    {
        lastError = null;
        return SOUL_STATUS_OK;
    }

    /// <summary>Copies a string the plugin passed.</summary>
    public static string Text(SoulStr s) => s.len == 0 ? string.Empty : Encoding.UTF8.GetString(s.ptr, checked((int)s.len));

    /// <summary>
    /// Writes a string result into the plugin's buffer and returns the call's status: SOUL_STATUS_OK
    /// (see Ok), or SOUL_STATUS_BUFFER_TOO_SMALL with the needed length when it does not fit.
    /// </summary>
    public static int WriteText(SoulStrBuf* output, string value)
    {
        var status = Write(output, value);
        if (status == SOUL_STATUS_OK)
        {
            return Ok();
        }

        lastError = "the buffer is too small";
        return status;
    }

    private static int Write(SoulStrBuf* output, string value)
    {
        var bytes = Encoding.UTF8.GetBytes(value);
        output->len = (nuint)bytes.Length;
        if ((nuint)bytes.Length > output->cap)
        {
            return SOUL_STATUS_BUFFER_TOO_SMALL;
        }

        bytes.CopyTo(new Span<byte>(output->ptr, bytes.Length));
        return SOUL_STATUS_OK;
    }

    // Stands in for every function a table leaves out. It ignores its arguments, which is safe
    // for every C calling convention of the supported targets: the caller passes and removes
    // them, and every interface function returns its status the same way.
    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static int Unsupported()
    {
        lastError = "not implemented by this host";
        return SOUL_STATUS_UNSUPPORTED;
    }

    internal void Register(uint plugin) => Hosts[plugin] = this;

    public void Dispose()
    {
        foreach (var (id, host) in Hosts)
        {
            if (host == this)
            {
                Hosts.TryRemove(id, out _);
            }
        }

        memory.ForEach(m => NativeMemory.Free((void*)m));
        memory.Clear();
    }

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static void* OnInterface(uint plugin, SoulStr name, ushort major, ushort minMinor, ushort* minorOut)
    {
        if (!Hosts.TryGetValue(plugin, out var host) || !host.tables.TryGetValue((Text(name), major), out var t) || t.Minor < minMinor)
        {
            return null;
        }

        if (minorOut != null)
        {
            *minorOut = t.Minor;
        }

        return (void*)t.Table;
    }

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static void OnLog(uint plugin, uint level, SoulStr message)
    {
        if (Hosts.TryGetValue(plugin, out var host))
        {
            host.log(plugin, level, Text(message));
        }
    }

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static int OnLastError(SoulStrBuf* output) => lastError is null ? SOUL_STATUS_NOT_FOUND : Write(output, lastError);
}

/// <summary>A loaded plugin library and its SoulPluginInfo.</summary>
public sealed unsafe class Plugin
{
    private Plugin(SoulPluginInfo* info) => Info = info;

    public SoulPluginInfo* Info { get; }

    /// <summary>Loads a plugin library and reads its SoulPluginInfo.</summary>
    public static Plugin Open(string path)
    {
        var entry = (delegate* unmanaged[Cdecl]<SoulPluginInfo*>)NativeLibrary.GetExport(NativeLibrary.Load(path), "soulshale_plugin_abi");
        var info = entry();
        if (info == null || info->abi_major != Host.AbiMajor)
        {
            throw new InvalidOperationException($"{path}: not a plugin library of ABI {Host.AbiMajor}");
        }

        return new Plugin(info);
    }

    /// <summary>Runs the plugin's load hook with the host's root table under the given plugin id.</summary>
    public void Load(Host host, uint id)
    {
        host.Register(id);
        Check("load", Info->load(host.Root, id));
    }

    /// <summary>Runs the plugin's enable hook; ctx is the host's context of the callback.</summary>
    public void Enable(SoulContext* ctx = null) => Check("enable", Info->enable(ctx));

    /// <summary>Runs the plugin's disable hook.</summary>
    public void Disable(SoulContext* ctx = null) => Check("disable", Info->disable(ctx));

    private static void Check(string hook, int status)
    {
        if (status != SOUL_STATUS_OK)
        {
            throw new InvalidOperationException($"the plugin's {hook} failed with status {status}");
        }
    }
}
