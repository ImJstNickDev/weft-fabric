"""The run modes of docs/testing.md."""
import dataclasses
import pathlib


@dataclasses.dataclass(frozen=True)
class Arm:
    name: str
    overlay: bool
    flags: tuple = ()
    overlay_file: pathlib.Path | None = None
    mods: tuple = ()  # more jars for the mods folder

    @property
    def jar(self):
        return "server-weft.jar" if self.overlay else "server.jar"

    def using(self, overlay_file=None, flags=()):
        return dataclasses.replace(self, overlay_file=overlay_file or self.overlay_file, flags=(*self.flags, *flags))


ARMS = {
    "S": Arm("S", overlay=False),
    "L": Arm("L", overlay=True, flags=("-Dweftfabric.mode=off",)),
    "O": Arm("O", overlay=True, flags=("-Dweftfabric.far-mobs=off",)),  # this one changes the game on purpose, so nothing could be compared
    "F": Arm("F", overlay=True),  # as the owner runs it, to measure
}
