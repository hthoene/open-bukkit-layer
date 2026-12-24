# SPDX-License-Identifier: Apache-2.0
"""Runs examples/worldguard on a server (scripts/worldguard-test.sh).

For each action the Java plugin logs WorldGuard's own answer ("worldguard <key> <0|1>") and the
native one the answer of the server's protection contract ("bridge <key> <0|1>"). WorldGuard's must
be those of EXPECTED, measured on Paper, and the contract's the same.
"""

import argparse
import hashlib
import os
import re
import shutil
import sys
import time
import uuid

import plugin_test as pt

ATTACKER, TARGET = "pt00000", "pt00001"
REGIONS = ["none", "member", "foreign", "allow", "deny"]


def expected():
    """WorldGuard's answers on Paper: key to 0 or 1."""
    out = {}
    for phase in ("player", "operator", "deopped"):
        for at in REGIONS:
            # An operator may build everywhere; hitting other players has no bypass.
            out[f"{phase}/break/{at}"] = int(phase == "operator" or at in ("none", "member", "deny"))
            out[f"{phase}/self/{at}"] = 1
            for to in REGIONS:
                # Not from or into denied PvP, nor into a region of others that does not allow it.
                out[f"{phase}/pvp/{at}/{to}"] = int(at != "deny" and to in ("none", "member", "allow"))
    return out


def offline_id(name):
    return uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3)


def regions():
    """WorldGuard's regions.yml: the columns are those of WorldGuardAnswersPlugin."""
    ours = "{unique-ids: [%s, %s]}" % (offline_id(ATTACKER), offline_id(TARGET))
    theirs = "{unique-ids: [%s]}" % offline_id("somebody")
    text = "regions:\n"
    for name, x, members, flags in (("member", 20, ours, "{}"), ("foreign", 40, theirs, "{}"),
                                    ("allow", 60, theirs, "{pvp: allow}"), ("deny", 80, ours, "{pvp: deny}")):
        text += (f"    {name}:\n        type: cuboid\n        priority: 0\n        min: {{x: {x}, y: -64, z: 0}}\n"
                 f"        max: {{x: {x + 9}, y: 100, z: 9}}\n        owners: {{}}\n        members: {members}\n"
                 f"        flags: {flags}\n")
    return text


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--server", required=True, help="the command that starts the host in the current directory")
    ap.add_argument("--loadbot", required=True)
    ap.add_argument("--jar", action="append", required=True, help="a plugin of the test (WorldGuard, WorldEdit)")
    ap.add_argument("--layer", required=True, help="the layer's plugin package")
    ap.add_argument("--out", required=True, help="the folder with the built plugins")
    ap.add_argument("--port", type=int, default=30890)
    ap.add_argument("--paper", action="store_true", help="the server is Paper")
    args = ap.parse_args()
    pt.run_gate()
    work = os.path.join(args.out, "server")
    plugins = os.path.join(work, "plugins")
    world = os.path.join(plugins, "WorldGuard", "worlds", "world")
    os.makedirs(world)
    shutil.copy2(os.path.join(args.out, "WorldGuardAnswers.jar"), plugins)
    for jar in args.jar:
        shutil.copy2(jar, plugins)
    if not args.paper:
        shutil.copytree(args.layer, os.path.join(plugins, "openbukkit"))
        shutil.copytree(os.path.join(args.out, "native"), os.path.join(plugins, "protection-asker"))
    for path, text in ((os.path.join(world, "regions.yml"), regions()),
                       (os.path.join(work, "server.properties"),
                        pt.PROPERTIES.format(port=args.port) + "level-type=minecraft\\:flat\nwhite-list=false\n"),
                       (os.path.join(work, "eula.txt"), "eula=true\n")):
        with open(path, "w") as fh:
            fh.write(text)

    problems = []
    server = pt.Server(args.server, work, args.port)
    bot = None
    try:
        if not server.wait_for(r"Done \(|For help, type", 300):
            sys.exit(f"the server did not start ({server.logpath})")
        bot = pt.Bot(args.loadbot, args.port, os.path.join(work, "bot.log"))
        bot.send("movement still")
        bot.send("target 2")
        for name in (ATTACKER, TARGET):
            if not server.wait_for(rf"{name}\S* logged in with entity id", 60):
                sys.exit(f"{name} did not join ({server.logpath})")
        for command, phase in ((None, "player"), (f"op {ATTACKER}", "operator"), (f"deop {ATTACKER}", "deopped")):
            if command:
                server.send(command)
            # WorldGuard makes a player's session within a second and keeps a bypass for two.
            time.sleep(3)
            server.send(f"worldguardanswers {phase} {ATTACKER} {TARGET}" + ("" if args.paper else " bridge"))
            if not server.wait_for(rf"done: {phase}", 60):
                problems.append(f"phase {phase} did not end")
    finally:
        if bot is not None:
            bot.quit()
        server.stop()
    text = server.text()
    for source in ("worldguard",) if args.paper else ("worldguard", "bridge"):
        answers = {key: int(value) for key, value in re.findall(rf"\b{source} (\S+/\S+) (-?\d+)", text)}
        for key, value in expected().items():
            if answers.get(key) != value:
                problems.append(f"{source} {key}: {answers.get(key)}, expected {value}")
        print(f"{source}: {len(answers)} answers")
    problems += re.findall(r".*protection check failed.*", text)
    for problem in problems:
        print("FAIL", problem)
    print(f"{len(problems)} problems; log {server.logpath}")
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
