#!/usr/bin/env python3
"""Turns the player files of a real world into files for synthetic players, without persons and places.

A player without a past costs the server less than a real one, because data packs make it write out whole players in every
tick. This gives the synthetic players a real past: advancements, statistics, recipes and what is in the inventory.

WORLD is only read. It contains the folders playerdata, advancements and stats, and so does OUT, which has to be new and
outside of the repository. Use it with: testkit.py load --history OUT

Only what is listed in this file is copied, everything else is left out: positions, ids, chat names, books, maps, data of
mods and all that later versions may add. Names of advancements, items, recipes and so on are only copied if several players
have them. Which real player became which synthetic one is random and not written down.
"""
import argparse
import collections
import gzip
import json
import pathlib
import random
import re
import sys

from weftclient import nbt
from weftclient.connection import offline_uuid
from weftclient.player import player_name
from weftclient.wire import BadData

REPOSITORY = pathlib.Path(__file__).resolve().parents[2]
SHARED_BY = 3  # a name that fewer players have could say who somebody is
NAME = re.compile(r"[\w.:/+ -]{1,200}", re.ASCII)
UUID = re.compile(r"[0-9a-f]{8}-?([0-9a-f]{4}-?){3}[0-9a-f]{12}", re.IGNORECASE)
MAX_FILE = 16 << 20
SOME_DAY = "2000-01-01 00:00:00 +0000"
EQUIPMENT = ("head", "chest", "legs", "feet", "offhand")

LEFT_OUT = {
    "Pos": "positions", "respawn": "respawn points", "LastDeathLocation": "death locations", "UUID": "player ids", "ender_pearls": "ender pearls",
    "RootVehicle": "vehicles", "ShoulderEntityLeft": "parrots", "ShoulderEntityRight": "parrots", "CustomName": "names of players",
    "minecraft:custom_name": "custom item names", "minecraft:lore": "item descriptions", "minecraft:written_book_content": "written books",
    "minecraft:writable_book_content": "books being written", "minecraft:profile": "player heads", "minecraft:map_id": "maps",
    "minecraft:lodestone_tracker": "lodestone compasses", "minecraft:custom_data": "item data of mods and data packs",
}


class Cleaner:
    """Copies what is harmless. `keep` decides about every name and is asked for each one."""

    def __init__(self, keep):
        self.keep = keep
        self.removed = collections.Counter()

    def _remove(self, key, default):
        self.removed[LEFT_OUT.get(key, default)] += 1

    def _name(self, value):
        if isinstance(value, str) and self.keep(value):
            return value
        self.removed["names that few players have"] += 1
        return None

    def _names(self, values):
        return nbt.List([name for name in map(self._name, _list(values)) if name is not None], nbt.STRING)

    def player(self, root):
        """The content of a player file."""
        rules = {
            "DataVersion": self._number, "Inventory": self._items, "EnderItems": self._items, "Tags": self._names, "equipment": self._equipment,
            "recipeBook": lambda book: {key: self._names(_dict(book).get(key)) for key in ("recipes", "toBeDisplayed")},
        }
        return self._apply(rules, root, "other data of the player")

    def _apply(self, rules, source, what):
        clean = {}
        for key, value in _dict(source).items():
            result = rules[key](value) if key in rules else None
            if result is None:
                self._remove(key, what)
            else:
                clean[key] = result
        return clean

    def _items(self, items):
        return nbt.List([clean for clean in map(self._item, _list(items)) if clean], nbt.COMPOUND)

    def _equipment(self, equipment):
        return self._apply(dict.fromkeys(EQUIPMENT, self._item), equipment, "other equipment")

    def _item(self, item):
        rules = {"id": self._name, "count": self._number, "Slot": self._number, "components": self._components}
        clean = self._apply(rules, item, "other parts of items")
        return clean if "id" in clean and "count" in clean else None

    def _components(self, components):
        rules = {
            "minecraft:enchantments": self._levels, "minecraft:stored_enchantments": self._levels,
            "minecraft:damage": self._number, "minecraft:repair_cost": self._number, "minecraft:dyed_color": self._number,
            "minecraft:ominous_bottle_amplifier": self._number, "minecraft:unbreakable": lambda _: {},
            "minecraft:potion_contents": self._some({"potion": self._name}), "minecraft:fireworks": self._some({"flight_duration": self._number}),
            "minecraft:trim": self._trim, "minecraft:container": self._container,
            "minecraft:bundle_contents": self._items, "minecraft:charged_projectiles": self._items,
        }
        return self._apply(rules, components, "other item data")

    def _some(self, rules):
        return lambda value: self._apply(rules, value, "other item data")

    def _trim(self, trim):
        clean = self._apply({"material": self._name, "pattern": self._name}, trim, "other item data")
        return clean if len(clean) == 2 else None

    def _container(self, slots):
        clean = [self._apply({"slot": self._number, "item": self._item}, slot, "other item data") for slot in _list(slots)]
        return nbt.List([slot for slot in clean if len(slot) == 2], nbt.COMPOUND)

    def _levels(self, levels):
        return {name: level for name, level in _dict(levels).items() if self._name(name) and self._number(level) in range(1, 256)}

    def _number(self, value):
        return value if type(value) in (nbt.Byte, nbt.Short, nbt.Int, nbt.Long, int) and abs(value) < 1 << 63 else None

    def advancements(self, source):
        clean = {}
        for name, progress in _dict(source).items():
            if name == "DataVersion":
                clean[name] = self._number(progress)
            elif self._name(name):
                criteria = [criterion for criterion in _dict(_dict(progress).get("criteria")) if self._name(criterion)]
                clean[name] = {"criteria": dict.fromkeys(criteria, SOME_DAY), "done": _dict(progress).get("done") is True}
        return clean

    def statistics(self, source):
        clean = {}
        for kind, values in _dict(_dict(source).get("stats")).items():
            if self._name(kind):
                clean[kind] = {name: _rounded(value) for name, value in _dict(values).items() if self._name(name) and type(value) is int}
        return {"stats": clean, "DataVersion": self._number(_dict(source).get("DataVersion"))}


def _dict(value):
    return value if isinstance(value, dict) else {}


def _list(value):
    return value if isinstance(value, list) else []


def _rounded(number):
    """Two digits: enough for a load test, and too little to recognise somebody by a play time."""
    unit = 10 ** max(0, len(str(abs(number))) - 2)
    return number // unit * unit


def _read_file(path):
    if path.is_symlink() or not path.is_file() or path.stat().st_size > MAX_FILE:
        raise BadData("not a normal file")
    return path.read_bytes()


FOLDERS = {  # how each kind of file is read, cleaned and written
    "playerdata": (".dat", nbt.read, Cleaner.player, lambda content: gzip.compress(nbt.write(content), mtime=0)),
    "advancements": (".json", json.loads, Cleaner.advancements, lambda content: json.dumps(content).encode()),
    "stats": (".json", json.loads, Cleaner.statistics, lambda content: json.dumps(content).encode()),
}


def read_players(world):
    """The files of every player with a readable player file, by id, and how many files could not be read."""
    players, unreadable = {}, 0
    for folder, (ending, read, _, _) in FOLDERS.items():
        for path in sorted((world / folder).glob(f"*{ending}")):
            if not UUID.fullmatch(path.stem):
                continue
            try:
                content = read(_read_file(path))
            except (BadData, ValueError, RecursionError, OSError):
                unreadable += 1
                continue
            if folder == "playerdata":
                players[path.stem] = {}
            if path.stem in players:
                players[path.stem][folder] = content
    return players, unreadable


def version(files):
    found = files["playerdata"].get("DataVersion")
    return found if isinstance(found, int) else 0


def play_time(files):
    time = _dict(_dict(_dict(files.get("stats")).get("stats")).get("minecraft:custom")).get("minecraft:play_time")
    return time if type(time) is int else 0


def known_names(server):
    """Names of players from the lists that a server keeps next to its world."""
    names = set()
    for file in ("usercache.json", "whitelist.json", "ops.json", "banned-players.json"):
        try:
            entries = _list(json.loads(_read_file(server / file)))
        except (BadData, ValueError, RecursionError, OSError):
            continue
        names.update(name for name in (_dict(entry).get("name") for entry in entries) if isinstance(name, str) and name)
    return names


def shared_names(players, forbidden):
    """All names that enough players have and that contain neither an id nor the name of a player."""
    owners = collections.defaultdict(set)
    for player, files in players.items():
        cleaner = Cleaner(lambda name: owners[name].add(player) or True)
        for folder, content in files.items():
            FOLDERS[folder][2](cleaner, content)
    # a short name such as "Al" is part of many harmless words, so it only counts when it stands alone
    rules = [re.escape(name) if len(name) > 4 else rf"(?<![a-z0-9]){re.escape(name)}(?![a-z0-9])" for name in forbidden]
    person = re.compile("|".join([UUID.pattern, *rules]), re.IGNORECASE)
    return {name for name, who in owners.items() if len(who) >= SHARED_BY and NAME.fullmatch(name) and not person.search(name)}


def anonymise(world, out, count):
    players, unreadable = read_players(world)
    newest = max(map(version, players.values()), default=0)
    current = {player: files for player, files in players.items() if version(files) == newest}
    if not current:
        sys.exit(f"no readable player file in {world / 'playerdata'}")
    names = known_names(world.parent)
    shared = shared_names(current, names)
    chosen = sorted(current.values(), key=play_time, reverse=True)[:count]
    random.SystemRandom().shuffle(chosen)

    cleaner = Cleaner(shared.__contains__)
    for number, files in enumerate(chosen, 1):
        for folder, content in files.items():
            ending, _, clean, write = FOLDERS[folder]
            (out / folder).mkdir(parents=True, exist_ok=True)
            (out / folder / f"{offline_uuid(player_name(number))}{ending}").write_bytes(write(clean(cleaner, content)))

    print(f"{len(chosen)} synthetic players from {len(players)} real ones: those who played most, all with files of the same game version")
    print(f"{unreadable} files could not be read and were left out")
    print(f"{len(names)} names of players were looked for in the names of advancements, tags and so on" if names else
          "WARNING: no usercache.json next to the world, so a player's name inside the name of an advancement or tag would not be noticed")
    print("removed:")
    for what, number in sorted(cleaner.removed.items()):
        print(f"  {number:7} {what}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("world", type=pathlib.Path)
    parser.add_argument("out", type=pathlib.Path)
    parser.add_argument("--players", type=int, default=25, help="how many synthetic players to make at most")
    args = parser.parse_args()
    if args.out.exists():
        sys.exit(f"{args.out} exists already")
    if args.out.resolve().is_relative_to(REPOSITORY):
        sys.exit("player data never goes into the repository")
    anonymise(args.world.resolve(), args.out, args.players)


if __name__ == "__main__":
    main()
