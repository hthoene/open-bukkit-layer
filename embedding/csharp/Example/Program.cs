// Example host: loads a plugin library, offers it soulshale.lifecycle with its data folder, runs
// its load, enable and disable hooks and stops. Usage: dotnet run --project Example <plugin library>
// SPDX-License-Identifier: Apache-2.0
using System.Runtime.CompilerServices;
using System.Runtime.InteropServices;
using OpenBukkit;
using OpenBukkit.Native;
using static OpenBukkit.Native.SoulNative;

internal static unsafe class Program
{
    private static void Main(string[] args)
    {
        using (var host = new Host((plugin, level, message) => Console.WriteLine($"[plugin {plugin}] {message}")))
        {
            var lifecycle = host.Table<SoulLifecycle>();
            lifecycle->major = SOUL_LIFECYCLE_MAJOR;
            lifecycle->data_dir = &DataDir;
            host.Provide("soulshale.lifecycle", SOUL_LIFECYCLE_MAJOR, 0, lifecycle);
            var plugin = Plugin.Open(args[0]);
            plugin.Load(host, 1);
            plugin.Enable();
            plugin.Disable();
        }

        Console.WriteLine("host stopped");
    }

    [UnmanagedCallersOnly(CallConvs = [typeof(CallConvCdecl)])]
    private static int DataDir(uint plugin, SoulStrBuf* output) => Host.WriteText(output, "plugins/hello/");
}
