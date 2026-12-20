# SPDX-License-Identifier: Apache-2.0
"""Log guard of the plugin lanes (scripts/behave_test.py, scripts/load_bench.py): every call the
layer rejected for its owner ("not allowed from this thread or task") or its phase ("failed with
status 7", a call from a thread outside any tick) and every listener that threw
("Could not pass event") in a server log becomes a finding with a stable key:

  log owner <call>                   a call rejected for its owner (Ctx.check WRONG_OWNER)
  log phase <call>                   a call rejected in this phase (status 7, e.g. from a network thread)
  log listener <event> <plugin>      a listener that threw (its first log line names the exception)

A finding fails the lane unless a pattern of the registry (scripts/behave-known.txt) matches its
key; a finding Paper's log has as well is no divergence.
"""

import re

OWNER = re.compile(r"(?:Exception|Error): ([^:\n]+?): not allowed from this thread or task")
PHASE = re.compile(r"(?:Exception|Error): ([^:\n]+?) failed with status 7\b")
LISTENER = re.compile(r"Could not pass event (\w+) to ([^\s:]+)")


def findings(text):
    """{key: first log line} of the guarded lines of a server log."""
    out = {}
    for line in text.splitlines():
        for m in OWNER.finditer(line):
            out.setdefault(f"log owner {m.group(1).strip()}", line.strip()[:300])
        for m in PHASE.finditer(line):
            out.setdefault(f"log phase {m.group(1).strip()}", line.strip()[:300])
        m = LISTENER.search(line)
        if m:
            out.setdefault(f"log listener {m.group(1)} {m.group(2)}", line.strip()[:300])
    return out


def unregistered(soulshale, paper, known):
    """The findings of Soulshale's log Paper's has not and no registered pattern matches: {key: line}."""
    return {k: v for k, v in soulshale.items()
            if k not in paper and not any(rx.search(k) for rx, _ in known)}
