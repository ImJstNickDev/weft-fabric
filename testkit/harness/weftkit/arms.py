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
    form: str = ""  # who runs the areas, see docs/threads.md. Empty: there are none

    @property
    def jar(self):
        return "server-weft.jar" if self.overlay else "server.jar"

    def using(self, overlay_file=None, flags=()):
        return dataclasses.replace(self, overlay_file=overlay_file or self.overlay_file, flags=(*self.flags, *flags))


def form_flags(form):
    return "-Dweftfabric.areas=true", f"-Dweftfabric.areas.form={form}"


def _with_areas(name, form):
    return Arm(name, overlay=True, flags=(*NOTHING_ON_PURPOSE, *form_flags(form)), form=form)


NOTHING_ON_PURPOSE = ("-Dweftfabric.far-mobs=off",)  # this one changes the game on purpose, so nothing could be compared
FORMS = {"one": "R1", "shuffled": "Rs", "hand": "Rh", "threads": "Rn"}
ARMS = {
    "S": Arm("S", overlay=False),
    "L": Arm("L", overlay=True, flags=("-Dweftfabric.mode=off",)),
    "O": Arm("O", overlay=True, flags=NOTHING_ON_PURPOSE),
    "F": Arm("F", overlay=True),  # as the owner runs it, to measure
    **{name: _with_areas(name, form) for form, name in FORMS.items()},
}
