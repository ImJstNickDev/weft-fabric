"""The names that Mojang gave to classes, methods and fields, if their private mapping files are on this machine."""
import functools
import re

from .settings import HOME

MOJANG, INTERMEDIARY = HOME / "mappings/server-mojang.txt", HOME / "mappings/mappings/mappings.tiny"
PRIMITIVE = {"void": "V", "boolean": "Z", "byte": "B", "char": "C", "short": "S", "int": "I", "long": "J", "float": "F", "double": "D"}
IN_GAME = re.compile(r"net\.minecraft\.class_\d+(?:\$class_\d+)*|(?:method|field|comp)_\d+")


def names():
    """Yields the kind (c, m or f), the name in the running game with dots, and the name that Mojang gave it."""
    short, members, owner = {}, [], None
    for line in MOJANG.read_text().splitlines():
        if line.startswith("#") or line.lstrip().startswith("#"):
            continue
        if not line.startswith(" "):
            owner, _, name = line.rstrip(":").partition(" -> ")
            short[owner] = name
        else:
            kind, name, arguments, new = re.fullmatch(r"\s+(?:\d+:\d+:)?(\S+) ([^\s(]+)(\(.*\))? -> (\S+)", line).groups()
            members.append((owner, kind, name, arguments, new))

    def descriptor(kind):
        plain = kind.rstrip("[]")
        return "[" * kind.count("[]") + (PRIMITIVE.get(plain) or "L" + short.get(plain, plain).replace(".", "/") + ";")

    mojang = {("CLASS", new.replace(".", "/")): name for name, new in short.items()}
    for owner, kind, name, arguments, new in members:
        described = descriptor(kind) if arguments is None else "(" + "".join(map(descriptor, filter(None, arguments[1:-1].split(",")))) + ")" + descriptor(kind)
        mojang["FIELD" if arguments is None else "METHOD", short[owner].replace(".", "/"), described, new] = name
    for line in INTERMEDIARY.read_text().splitlines()[1:]:
        kind, *key, name = line.split("\t")
        if (kind, *key) in mojang:
            yield kind[0].lower(), name.replace("/", "."), mojang[kind, *key]


@functools.cache
def _known():
    return {name: mojang for _, name, mojang in names()} if MOJANG.exists() and INTERMEDIARY.exists() else {}


def translate(text):
    """The same text with Mojang's names where the running game has numbers."""
    return IN_GAME.sub(lambda found: _known().get(found.group(), found.group()), text)
