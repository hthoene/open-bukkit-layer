#!/usr/bin/env python3
"""Generates the Python (cffi) and TypeScript (koffi) bindings of the plugin ABI from its C header.

    python3 generate.py python <soulshale.h> <out dir>       # _soulshale_cffi.py, soulshale_constants.py
    python3 generate.py typescript <soulshale.h> <out dir>   # soulshale.ts

Both read the header the way a C compiler does (pycparser, after dropping the preprocessor
lines): every record, function type and integer constant; the interface names (string macros)
become plain constants.
"""
# SPDX-License-Identifier: Apache-2.0
import re
import sys
from pathlib import Path

DEFINE = re.compile(r"^#define\s+(\w+)\s+(.+?)\s*$")
INT = re.compile(r"^(-?\d+)(?:u|ull|ll|l)?$", re.IGNORECASE)


def read(header):
    """The declarations without preprocessor lines and C++ guards; integer and string macros."""
    decls, ints, strings, skip = [], {}, {}, False
    for line in Path(header).read_text(encoding="utf-8").splitlines():
        if line.startswith("#ifdef __cplusplus"):
            skip = True
        elif skip and line.startswith("#endif"):
            skip = False
        elif skip:
            pass
        elif line.startswith("#"):
            m = DEFINE.match(line)
            if m and INT.match(m.group(2)):
                ints[m.group(1)] = int(INT.match(m.group(2)).group(1))
            elif m and m.group(2).startswith('"'):
                strings[m.group(1)] = m.group(2).strip('"')
        else:
            decls.append(line)
    return "\n".join(decls), ints, strings


def python(header, out):
    import cffi

    decls, ints, strings = read(header)
    ffi = cffi.FFI()
    # The entry point every plugin library exports (`SoulEntryFn`).
    entry = "const SoulPluginInfo *soulshale_plugin_abi(void);\n"
    ffi.cdef(decls + "\n" + entry + "".join(f"#define {k} {v}\n" for k, v in ints.items()))
    ffi.set_source("_soulshale_cffi", None)
    ffi.emit_python_code(str(out / "_soulshale_cffi.py"))
    consts = "".join(f"{k} = {v!r}\n" for k, v in [*ints.items(), *sorted(strings.items())])
    (out / "soulshale_constants.py").write_text(
        f'"""Constants and interface names of the plugin ABI. Generated from {Path(header).name}."""\n'
        f"{consts}", encoding="utf-8")


PRELUDE = """
typedef unsigned long size_t; typedef unsigned char uint8_t; typedef signed char int8_t;
typedef unsigned short uint16_t; typedef short int16_t; typedef unsigned int uint32_t;
typedef int int32_t; typedef unsigned long long uint64_t; typedef long long int64_t;
"""
PRIMITIVES = {"size_t", "uint8_t", "int8_t", "uint16_t", "int16_t", "uint32_t", "int32_t",
              "uint64_t", "int64_t", "void", "char", "float", "double", "int", "_Bool"}


class Koffi:
    """Turns pycparser's tree into koffi declarations. koffi needs every type a declaration uses by
    value before it, so they are written in dependency order; a pointer to a record that is not
    declared yet is a `void *`."""

    def __init__(self):
        self.lines = []
        self.known = set(PRIMITIVES)
        self.fn_types = set()
        self.entries = {}

    def type(self, node, ctx):
        from pycparser import c_ast

        if isinstance(node, c_ast.TypeDecl):
            inner = node.type
            const = "const " if "const" in node.quals else ""
            if isinstance(inner, c_ast.IdentifierType):
                name = " ".join(inner.names)
                # A C function pointer type is a pointer to a koffi prototype.
                return const + name + (" *" if name in self.fn_types else "")
            if isinstance(inner, c_ast.Struct):
                return const + inner.name
        if isinstance(node, c_ast.PtrDecl):
            if isinstance(node.type, c_ast.FuncDecl):
                return self.proto(f"{ctx}Fn", node.type) + " *"
            target = self.type(node.type, ctx)
            base = target.removeprefix("const ")
            return f"{target} *" if base in self.known else "void *"
        if isinstance(node, c_ast.ArrayDecl):
            return f"koffi.array('{self.type(node.type, ctx)}', {node.dim.value})"
        raise ValueError(f"unsupported type in {ctx}: {node}")

    @staticmethod
    def deps(node, out):
        """The names `node` needs declared first: types used by value, function pointer types."""
        from pycparser import c_ast

        if isinstance(node, c_ast.IdentifierType):
            out.add(" ".join(node.names))
        elif isinstance(node, c_ast.Struct):
            if node.decls is None:
                out.add(node.name)
            for f in node.decls or []:
                Koffi.deps(f.type, out)
        elif isinstance(node, c_ast.PtrDecl):
            if isinstance(node.type, c_ast.FuncDecl):
                Koffi.deps(node.type, out)
        elif isinstance(node, c_ast.FuncDecl):
            Koffi.deps(node.type, out)
            for p in node.args.params if node.args else []:
                Koffi.deps(p.type, out)
        elif isinstance(node, (c_ast.TypeDecl, c_ast.ArrayDecl)):
            Koffi.deps(node.type, out)
        return out

    def add(self, name, node):
        self.entries[name] = node

    def emit(self, name, visiting=()):
        if name in self.known or name not in self.entries or name in visiting:
            return
        node = self.entries[name]
        for dep in sorted(self.deps(node, set()) - {name}):
            self.emit(dep, (*visiting, name))
        from pycparser import c_ast

        if isinstance(node, c_ast.Struct):
            self.record(node)
        elif isinstance(node, c_ast.PtrDecl):
            self.proto(name, node.type)
            self.fn_types.add(name)
        else:
            self.lines.append(f"koffi.alias('{name}', '{self.type(node, name)}');")
            self.known.add(name)

    def proto(self, name, func):
        result = self.type(func.type, name)
        params = []
        for i, p in enumerate(func.args.params if func.args else []):
            t = self.type(p.type, f"{name}_{i}")
            if t != "void":
                params.append(t if t.startswith("koffi.") else f"'{t}'")
        self.lines.append(f"koffi.proto('{name}', '{result}', [{', '.join(params)}]);")
        self.known.add(name)
        return name

    def record(self, struct):
        fields = []
        for f in struct.decls or []:
            t = self.type(f.type, f"{struct.name}_{f.name}")
            fields.append(f"{f.name}: {t}" if t.startswith("koffi.") else f"{f.name}: '{t}'")
        self.lines.append(f"koffi.struct('{struct.name}', {{ {', '.join(fields)} }});")
        self.known.add(struct.name)


def typescript(header, out):
    from pycparser import CParser, c_ast

    decls, ints, strings = read(header)
    decls = re.sub(r"/\*.*?\*/", " ", decls, flags=re.S)
    tree = CParser().parse(PRELUDE + decls, filename=Path(header).name)
    k = Koffi()
    order, declared = [], []
    for node in tree.ext:
        t = getattr(node, "type", None)
        struct = t.type if isinstance(t, c_ast.TypeDecl) else t
        if isinstance(node, c_ast.Typedef) and node.name in PRIMITIVES:
            continue
        if isinstance(struct, c_ast.Struct):
            if struct.decls is not None:  # a record (`struct X {...};` or `typedef struct X {...} X;`)
                k.add(struct.name, struct)
                order.append(struct.name)
            else:
                declared.append(struct.name)
        elif isinstance(node, c_ast.Typedef):
            k.add(node.name, t)
            order.append(node.name)
    # Records the header only declares are opaque handles (`SoulContext`).
    opaque = [n for n in declared if n not in k.entries]
    k.known.update(opaque)
    for name in order:
        k.emit(name)
    consts = "".join(f"export const {n} = {v!r};\n" for n, v in ints.items())
    consts += "".join(f"export const {n} = {v!r};\n" for n, v in sorted(strings.items()))
    text = (
        f"// The plugin ABI for koffi. Generated from {Path(header).name}; do not edit.\n"
        "// SPDX-License-Identifier: Apache-2.0\n"
        "import koffi from 'koffi';\n\n"
        + "".join(f"koffi.opaque('{n}');\n" for n in opaque)
        + "\n".join(k.lines) + "\n\n" + consts
    )
    (out / "soulshale.ts").write_text(text, encoding="utf-8")


def main():
    if len(sys.argv) != 4 or sys.argv[1] not in ("python", "typescript"):
        sys.exit(__doc__)
    out = Path(sys.argv[3])
    out.mkdir(parents=True, exist_ok=True)
    {"python": python, "typescript": typescript}[sys.argv[1]](sys.argv[2], out)


if __name__ == "__main__":
    main()
