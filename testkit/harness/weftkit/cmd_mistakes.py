"""mistakes: a server that makes one known mistake against stock Fabric. The machines have to notice every one of them."""
import argparse
import concurrent.futures
import dataclasses
import itertools
import json
import pathlib
import re

from . import cmd_machines, machines, rare, report, voidworld
from .arms import ARMS
from .settings import ROOT, SETTINGS

MODULE = ROOT / "testkit/mistakes"
JAR = MODULE / "build/libs/weft-testkit-mistakes.jar"
COMPARABLE = "events", "visible"  # with threads the exact numbers differ without any mistake, so who only sees those sees nothing


def register(commands):
    parser = commands.add_parser("mistakes", help="make known mistakes on purpose and check that the machines notice them")
    parser.add_argument("--only", default="", help="regular expression for the names")
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--all-copies", action="store_true", help="not only one copy of each machine")
    parser.add_argument("--every", type=int, help="for mistakes that need bad luck: once in so many chances, instead of what the mistake says")
    parser.add_argument("--list", action="store_true", help="only show them")
    parser.set_defaults(run=run)


def load():
    """Every mistake with its name, from src/main/resources/mistakes. Those with "restart" can only be seen in the world that was saved."""
    for file in sorted((MODULE / "src/main/resources/mistakes").glob("*.json")):
        yield {"name": file.stem, **json.loads(file.read_text())}


def differences(copies, folders):
    """Machine and the first tick of each difference that could also be seen if the second arm had threads."""
    runs = [cmd_machines.read(pathlib.Path(folder))[0] for folder in folders]
    for _, plot in copies:
        found = [cmd_machines.first_difference(*({kind: run[place.name][kind]} for run in runs)) for place in (plot, *plot.others) for kind in COMPARABLE]
        if any(found):
            yield plot.name, sorted({(tick, kind) for tick, (kind,) in filter(None, found)})


def try_out(mistake, args):
    """Returns the copies that do not even work without the mistake, one line for each that noticed it, and the ids of which none did."""
    arms = [ARMS["S"], dataclasses.replace(ARMS["S"], name=mistake["name"], mods=(JAR,), flags=(f"-Dweftkit.mistake={mistake['name']}",))]
    options = argparse.Namespace(alone=False, free=False, no_restart=not mistake.get("restart"), ticks=None, seed=args.seed)
    chosen = [machine for machine in machines.load() if re.match(mistake["machines"], machine.id)]
    noticed, broken = {}, []
    for group in sorted({machine.group for machine in chosen}):
        copies = cmd_machines.layout([machine for machine in chosen if machine.group == group], args.seed, single=not args.all_copies)
        result, _ = cmd_machines.run_group(arms, copies, options)
        works = {plot.name: machine.works for machine, plot in copies}
        broken += [name for name, counted in result.idle.items() if not works[name](counted)]
        for name, found in differences(copies, result.folders):
            noticed[name] = f"{name}: {', '.join(f'{kind} from tick {tick}' for tick, kind in found)}"
        for name in result.idle:
            noticed.setdefault(name, f"{name}: does not work")
        for name, wrong in result.items.items():
            noticed[name] = f"{noticed.get(name, name + ':')}, {len(wrong)} numbered items wrong"
        if result.rest:
            noticed["rest"] = f"outside of the machines: {result.rest[1]} from tick {result.rest[0]}"
    return broken, list(noticed.values()), sorted({machine.id for machine in chosen} - {name.split()[0] for name in noticed})


def run(args):
    chosen = [mistake for mistake in load() if re.match(args.only, mistake["name"])]
    if args.list:
        report.table(["name", "point", "mistake", "machines"], [[mistake[key] for key in ("name", "point", "text", "machines")] for mistake in chosen])
        return 0
    if not JAR.exists():
        raise SystemExit(f"{JAR} is missing: run ./gradlew :testkit:mistakes:assemble")
    voidworld.make_template()
    servers = rare.servers(chosen)
    chosen = [mistake for mistake in chosen if "every" not in mistake]
    rows, passed = [], True
    with concurrent.futures.ThreadPoolExecutor(max(1, SETTINGS["parallel_servers"] // 2)) as pool:
        unlucky = [pool.submit(rare.try_out, JAR, mistakes, args) for mistakes in servers]
        for mistake, (broken, noticed, silent) in zip(chosen, pool.map(lambda mistake: try_out(mistake, args), chosen)):
            print(f"{mistake['name']}: {mistake['text']}", *(noticed[:3] or ["NOT NOTICED"]), *(f"no copy of {name} noticed it" for name in silent if noticed),
                  *(f"does not work without the mistake either: {name}" for name in broken), sep="\n  ", flush=True)
            rows.append([mistake["name"], mistake["point"], len(noticed), len(broken)])
            passed &= bool(noticed) and not broken
    head = ["mistake", "point of docs/parity.md", "machines that notice it", "machines that never work"]
    if rows:
        report.table(head, rows)
    noticed, rows_of_rare = rare.show(list(itertools.chain.from_iterable(task.result() for task in unlucky)))
    return report.save("mistakes", passed and noticed, seed=args.seed, mistakes=[dict(zip(head, row)) for row in rows], rare=rows_of_rare)
