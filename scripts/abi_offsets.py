#!/usr/bin/env python3
"""Fails on hand-written positions in native ABI records: the layer reads and writes records
only through the generated bindings (openbukkit-jvm/java/src/org/openbukkit/abi).

A hand-made offset silently goes stale when the bindings change (#809: WeatherInfo fields read
past the record's end). Flagged outside the generated code:

- a field access (get/set/asSlice on a MemorySegment) whose offset has a number other than a
  plain 0, adds a record's SIZE, or uses a constant or local variable defined that way;
- a record size taken from a constant defined with a number (``reinterpret(FOO_SIZE)`` with
  ``FOO_SIZE = 112``);
- a function linked by its table offset (``Native.link``) instead of the generated wrapper;
- an interface table looked up (``Native.table``) with a major version other than the generated
  binding's ``MAJOR`` (a hand-written major finds nothing once the ABI's major differs).

A number may only scale an index into an array of scalars (``4L * i``). A line that must stay (a layout that is not part of
the plugin ABI) carries ``// abi-literal: <reason>`` on it or on the line above.
"""
# SPDX-License-Identifier: Apache-2.0
import pathlib
import re
import sys

ROOTS = ["bukkit/src", "bukkit/test", "nms/src", "compat", "openbukkit-jvm/java/src", "embedding/java/src"]
GENERATED = "/org/openbukkit/abi/"
MARK = "abi-literal:"

ACCESS = re.compile(r"\.(get|set|asSlice)\(\s*(?:(?:ValueLayout\.)?(?:JAVA_[A-Z_]+|ADDRESS)(?:\.\w+\([^()]*\))*\s*,\s*)?")
LINK = re.compile(r"\bNative\.link\(")
TABLE = re.compile(r"\bNative\.table\(")
BOUND_MAJOR = re.compile(r"^(?:[\w.]*\.)?Soul\w+\.MAJOR$|^major$")
RESIZE = re.compile(r"\.reinterpret\(")
NUMBER = re.compile(r"(?<![\w.])(\d[\d_]*[lL]?|0[xX][0-9a-fA-F_]+[lL]?)(?![\w.])")
SIZE_ = r"\(?[\w.]*\bSIZE\)?"
SCALED = re.compile(r"[\w.()+]+\s*\*\s*" + SIZE_ + r"|" + SIZE_ + r"\s*\*\s*[\w.()+]+")
FACTOR = re.compile(r"(?<![\w.])\(?\d[\d_]*[lL]?\)?\s*\*|\*\s*\(?\d[\d_]*[lL]?\)?(?![\w.])")


def argument(line, start):
    """The first argument from ``start`` (up to the top-level comma or closing paren)."""
    depth = 0
    for i in range(start, len(line)):
        c = line[i]
        if c in "([{":
            depth += 1
        elif c in ")]}":
            if depth == 0:
                return line[start:i]
            depth -= 1
        elif c == "," and depth == 0:
            return line[start:i]
    return None


SCALARS = ("1", "2", "4", "8")  # one scalar: an out-parameter or an item of a list
CALL = re.compile(r"[\w.]+\([^()]*\)")


def flat(expr):
    """``expr`` with calls (runtime values) folded away."""
    while True:
        folded = CALL.sub("CALL", expr)
        if folded == expr:
            return expr
        expr = folded


def literal(expr):
    """A number in ``expr`` that is neither a plain 0 nor scales an index."""
    expr = flat(expr)
    while True:
        scaled = FACTOR.sub("*", expr)
        if scaled == expr:
            break
        expr = scaled
    if any(n != "0" for n in NUMBER.findall(expr)):
        return "a literal number"
    return None


def bad_value(expr):
    """Why an offset expression (or the value of one) is hand-made, or None."""
    if expr.strip() == "0":
        return None
    why = literal(expr)
    if why:
        return why
    if re.search(r"\bSIZE\b", SCALED.sub("", flat(expr))):
        return "a record's SIZE as a field position"
    return None


def definitions(text):
    """Constants and locals of a file: name -> right-hand sides."""
    defs = {}
    for m in re.finditer(r"\b(?:long|int|var)\s+(\w+)\s*=\s*([^;]+);", text):
        defs.setdefault(m.group(1), []).append(m.group(2))
    return defs


def through(expr, defs, rule):
    """Applies ``rule`` to ``expr`` with its constants and locals put in (one level)."""
    names = [n for n in re.findall(r"(?<![\w.])([A-Za-z_]\w*)\b", expr) if n in defs]
    for name in names:
        for rhs in defs[name]:
            why = rule(re.sub(r"(?<![\w.])" + name + r"\b", "(" + rhs.strip() + ")", expr))
            if why:
                return f"{name} = {rhs.strip()} ({why})"
    return None


def check(path):
    text = path.read_text(encoding="utf-8")
    lines = text.splitlines()
    defs = definitions(text)
    problems = []

    def allowed(i):
        return MARK in lines[i] or (i > 0 and MARK in lines[i - 1])

    for i, line in enumerate(lines):
        code = line.split("//", 1)[0]
        if allowed(i):
            continue
        if LINK.search(code):
            problems.append((i, "links a function by its table offset: use the generated wrapper"))
        for m in TABLE.finditer(code):
            first = argument(code, m.end())
            major = argument(code, m.end() + len(first) + 1) if first is not None else None
            if major is not None and not BOUND_MAJOR.match(major.strip()):
                problems.append((i, f"table looked up with major `{major.strip()}`: use the binding's MAJOR"))
        for m in ACCESS.finditer(code):
            if m.group(0).rstrip().endswith("(") and m.group(1) != "asSlice":
                continue  # get(...)/set(...) of something that is not a MemorySegment access
            expr = argument(code, m.end())
            if expr is not None:
                why = bad_value(expr) or through(expr, defs, bad_value)
                if why:
                    problems.append((i, f"offset `{expr.strip()}` uses {why}"))
        for m in RESIZE.finditer(code):
            expr = argument(code, m.end())
            if expr is not None and expr.strip() not in SCALARS:
                why = literal(expr) or through(expr, defs, literal)
                if why:
                    problems.append((i, f"record size `{expr.strip()}` uses {why}"))
    return [(path, i + 1, msg) for i, msg in problems]


def main():
    root = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else ".")
    problems = []
    for base in ROOTS:
        for path in sorted((root / base).rglob("*.java")):
            if GENERATED not in path.as_posix():
                problems += check(path)
    for path, line, msg in problems:
        print(f"{path.relative_to(root)}:{line}: {msg}")
    if problems:
        print(f"{len(problems)} hand-written ABI positions: read and write records through the generated bindings")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
