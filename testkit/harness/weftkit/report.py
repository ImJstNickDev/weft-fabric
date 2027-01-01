"""How the commands show and store their results."""
import datetime
import functools
import json

from .server import ServerProblem
from .settings import setting_path


def table(head, rows):
    rows = [[str(cell) for cell in row] for row in (head, *rows)]
    widths = [max(len(row[column]) for row in rows) for column in range(len(head))]
    for row in rows:
        print("  ".join(cell.ljust(width) for cell, width in zip(row, widths)).rstrip())


def save(name, passed, **details):
    """Writes the result of one command as one line of JSON."""
    folder = setting_path("results")
    folder.mkdir(parents=True, exist_ok=True)
    now = datetime.datetime.now()
    file = folder / f"{name}-{now:%m%d-%H%M%S}.json"
    file.write_text(json.dumps({"test": name, "time": now.isoformat(timespec="seconds"), "passed": passed, **details}) + "\n")
    print(f"{'PASSED' if passed else 'FAILED'}, summary in {file}")
    return 0 if passed else 1


def command(name):
    """For the function behind a command: a server that breaks off is a failed test with a summary, not an error in the harness."""
    def decorate(run):
        @functools.wraps(run)
        def wrapper(args):
            try:
                return run(args)
            except ServerProblem as problem:
                print(problem)
                return save(name, False, problem=str(problem))
        return wrapper
    return decorate
