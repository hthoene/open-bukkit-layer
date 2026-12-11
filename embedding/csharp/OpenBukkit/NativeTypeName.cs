// SPDX-License-Identifier: Apache-2.0
namespace OpenBukkit.Native;

/// <summary>The C type of a generated field or parameter (used by the ClangSharp bindings).</summary>
[AttributeUsage(AttributeTargets.All, AllowMultiple = false)]
internal sealed class NativeTypeNameAttribute(string name) : Attribute
{
    public string Name { get; } = name;
}
