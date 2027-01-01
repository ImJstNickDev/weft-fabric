"""Mistakes that need bad luck, for example two threads in the same slot at the same moment.

Threads could make them on both servers of a test, and then no comparison would help. So only the server with the mistakes
runs, and only its numbered items can show them. All of them share this server, and each has machines of its own.
"""
import argparse
import dataclasses
import json
import re

from . import cmd_machines, machines, report
from .arms import ARMS

HEAD = ["mistake that needs bad luck", "once in", "chances", "happened", "numbered items wrong", "machines that notice it"]


def servers(mistakes):
    """What can share a server: those that show at once, and those that only show after a crash."""
    rare = [mistake for mistake in mistakes if "every" in mistake]
    return [some for some in ([mistake for mistake in rare if bool(mistake.get("crash")) == crash] for crash in (False, True)) if some]


def try_out(jar, mistakes, args):
    """Returns one row of the table for each mistake."""
    every = {mistake["name"]: args.every or mistake["every"] for mistake in mistakes}
    flag = f"-Dweftkit.mistake={','.join(f'{name}:{chances}' for name, chances in every.items())}"
    server = dataclasses.replace(ARMS["S"], name="rare", mods=(jar,), flags=(flag,))
    options = argparse.Namespace(free=False, ticks=None, seed=args.seed)
    # the mod looks for the name of the mistake at the beginning of the name of a machine
    chosen = [dataclasses.replace(machine, id=f"{mistake['name']} {machine.id}") for mistake in mistakes for machine in machines.load() if re.match(mistake["machines"], machine.id)]
    copies = cmd_machines.layout(chosen, args.seed, single=not args.all_copies)
    if mistakes[0].get("crash"):
        _, ((folder, wrong),) = cmd_machines.crash_after_saving([server], copies, options)
    else:
        plan = cmd_machines.scenario(copies, 1, max(machine.ticks for machine in chosen), args.seed)
        folder, = cmd_machines.run_arms([server], [cmd_machines.world(copies)], [plan], chosen[0].group)
        result = cmd_machines.Result(copies)
        result.count_numbers(folder / "weftkit", 0, 0)
        wrong = result.items
    luck = json.loads((folder / "weftkit/mistakes.json").read_text())
    rows = []
    for mistake in mistakes:
        name = mistake["name"]
        noticed = {machine: lines for machine, lines in wrong.items() if machine.startswith(f"{name} ")}
        shown = [f"{machine}: {len(lines)} numbered items wrong, {lines[0]}" for machine, lines in noticed.items()]
        print(f"{name}: {mistake['text']}", *(shown[:3] or ["NOT NOTICED"]), sep="\n  ", flush=True)
        rows.append([name, every[name], luck[name]["chances"], luck[name]["times"], sum(map(len, noticed.values())), len(noticed)])
    return rows


def show(rows):
    """Prints the table, and returns whether all of them were noticed and what the report keeps."""
    if rows:
        report.table(HEAD, rows)
    return all(row[-1] for row in rows), [dict(zip(HEAD, row)) for row in rows]
