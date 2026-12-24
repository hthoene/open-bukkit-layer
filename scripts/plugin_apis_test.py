# SPDX-License-Identifier: Apache-2.0
"""Runs the test plugins of examples/pluginapis on a server (scripts/plugin-apis-test.sh).

The plugins log "ok: <what>" and "FAILED: <what>" for each check, and "done: <phase>" at the end of a
phase, which a console command starts. The run fails on a failed check, on a phase that does not end
(a hang), on a line of the native plugin that is missing and on an error in the log no check expects.
"""

import argparse
import os
import re
import shutil
import sys
import time

import plugin_test as pt

# What each phase does: the console commands and the phase of ApisClient's command.
PHASES = [
    ([], "run"),
    (["soulshale plugins disable ApisShop"], "gone"),
    (["soulshale plugins enable ApisShop"], "back"),
    (["soulshale plugins reload ApisShop"], "back"),
    (["soulshale plugins reload"], "run"),
    (["soulshale plugins disable apis-native"], "nonative"),
]
# Log lines of a phase besides those of the Java plugins, awaited before the next one.
NATIVE = [r"\[apis-native\] thread: status 0, [1-9]", r"\[apis-native\] later: status 0, [1-9]",
          r"\[apis-native\] heard apisshop:sold: status 0, [1-9]"]
WAITING = r"ok: the waiting thread of a disabled plugin goes on: .*disabled before the answer came"
ERRORS = re.compile(r"\b(ERROR|SEVERE|panicked|watchdog)\b", re.IGNORECASE)
# The function that throws is logged with its trace.
EXPECTED = re.compile(r"The function boom of apisshop failed|the till is jammed|repeats of this error are counted")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--server", required=True, help="the command that starts the host in the current directory")
    ap.add_argument("--layer", required=True, help="the layer's plugin package")
    ap.add_argument("--out", required=True, help="the folder with the built plugins")
    ap.add_argument("--port", type=int, default=30870)
    ap.add_argument("--paper", action="store_true", help="the server is Paper")
    args = ap.parse_args()
    pt.run_gate()
    work = os.path.join(args.out, "server")
    plugins = os.path.join(work, "plugins")
    os.makedirs(plugins)
    for jar in ("shop.jar", "client.jar"):
        shutil.copy2(os.path.join(args.out, jar), plugins)
    if not args.paper:
        shutil.copytree(args.layer, os.path.join(plugins, "openbukkit"))
        shutil.copytree(os.path.join(args.out, "native"), os.path.join(plugins, "apis-native"))
    with open(os.path.join(work, "server.properties"), "w") as fh:
        fh.write(pt.PROPERTIES.format(port=args.port))
    with open(os.path.join(work, "eula.txt"), "w") as fh:
        fh.write("eula=true\n")

    problems = []
    server = pt.Server(args.server, work, args.port)
    try:
        if not server.wait_for(r"Done \(|For help, type", 300):
            sys.exit(f"the server did not start ({server.logpath})")
        for commands, phase in PHASES[:1] if args.paper else PHASES:
            before = len(server.text())
            for command in commands:
                server.send(command)
            if commands and not wait_until(lambda: settled(server.text()[before:], commands[0]), 60):
                problems.append(f"no answer to: {commands[0]}")
            server.send(f"apis {phase}")
            wanted = [rf"done: {phase}"]
            if phase == "run" and not args.paper:
                wanted += NATIVE
            if phase == "gone":
                wanted.append(WAITING)
            for pattern in wanted:
                if not wait_until(lambda p=pattern: re.search(p, server.text()[before:]), 60):
                    problems.append(f"phase {phase} {commands}: no line {pattern}")
    finally:
        server.stop()
    if server.proc.returncode != 0:
        problems.append(f"the server ended with {server.proc.returncode}")
    lines = server_lines(server)
    passed = 0
    for line in lines:
        if "FAILED:" in line or (ERRORS.search(line) and not EXPECTED.search(line)):
            problems.append(line)
        passed += "ok: " in line
    for problem in problems:
        print("FAIL", problem)
    print(f"{passed} checks passed, {len(problems)} problems; log {server.logpath}")
    sys.exit(1 if problems or passed == 0 else 0)


def wait_until(done, timeout):
    end = time.time() + timeout
    while time.time() < end:
        if done():
            return True
        time.sleep(0.2)
    return False


def settled(text, command):
    """Whether the server's answer to a plugin command is in the log."""
    if command.endswith("disable ApisShop"):
        return "Disabling ApisShop" in text
    if command.endswith("disable apis-native"):
        return re.search(r"apis-native|Apis Native", text)
    if command.endswith("plugins reload"):
        return "Enabling ApisClient" in text and "Enabling ApisShop" in text
    return "Enabling ApisShop" in text


def server_lines(server):
    with open(server.logpath, errors="replace") as fh:
        return [line.rstrip() for line in fh]


if __name__ == "__main__":
    main()
