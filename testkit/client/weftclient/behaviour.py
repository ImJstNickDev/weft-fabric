"""What a synthetic player does in each of its ticks.

A pure function of the seed, the number of the player and the tick, so two runs send the same things.
"""
import math
import random
from typing import NamedTuple

LANE = 48  # blocks a walker goes in the direction of +x before it comes back; needs flat ground, 3 blocks wide
WALK_TICKS = 224  # for one lane: 0.214 blocks per tick, a player walks 0.216
PAUSE_TICKS = 40  # at each end of the lane
CIRCLE = 64  # radius in blocks of the circle a flying player makes, 40 seconds long
FLYING_SPEED = 0.5  # blocks per tick, a creative player reaches 0.54
TRAVELLING_SPEED = 1.6  # blocks per tick, with an elytra and rockets
FORWARD = 1  # the key as it is sent in player_input

# What the harness puts into the hotbar.
SWORD, SPYGLASS, BLOCK, STICK = range(4)

PERIOD = 100  # ticks; one script starts in each period
SCRIPTS = {  # tick within the period: what happens then
    "rest": {},
    "swing": {0: [("swing",)]},
    "change slot": {0: [("slot", STICK)], 40: [("slot", SWORD)]},
    "inventory": {40: [("close_inventory",)]},  # opening the own inventory sends nothing
    "attack": {0: [("attack",)]},
    # looks down, so the item lands at the feet and comes back after its delay of 40 ticks, or when a walker returns
    "drop": {0: [("slot", STICK)], 10: [("drop",)], 20: [("slot", SWORD)]},
    "use": {0: [("slot", SPYGLASS)], 5: [("use",)], 45: [("release",)], 50: [("slot", SWORD)]},
    "build": {0: [("slot", BLOCK)], 10: [("place",)], 30: [("dig",)], **{tick: [("swing",)] for tick in range(31, 45)}, 45: [("dug",)], 60: [("slot", SWORD)]},
}
MOVING = ("rest", "rest", "swing", "change slot", "inventory")
CHOICES = {
    "stand": ("rest", "rest", "rest", *(name for name in SCRIPTS if name != "rest")),
    "walk": (*MOVING, "drop", "attack"),
    "fly": MOVING,
    "stay": ("rest", "rest", "swing", "change slot", "inventory", "use"),  # in somebody's house, so nothing may change there
    "travel": MOVING,
}
LOOK_DOWN_TICKS = 15

GLANCE_PERIOD, GLANCE_TICKS = 160, 60  # the head moves in 60 of 160 ticks


class Step(NamedTuple):
    x: float  # relative to the place where the player started
    z: float
    yaw: float
    pitch: float
    keys: int
    actions: tuple


class Behaviour:
    def __init__(self, kind, seed, number, radius=None):
        self.kind = kind
        self.flies = kind in ("fly", "travel")
        self.on_ground = not self.flies
        self._radius = radius or CIRCLE  # of the circle that a travelling player makes
        self._seed = f"{seed} {number}"
        chance = random.Random(self._seed)
        self._angle = chance.uniform(0, math.tau)
        self._delay = chance.randrange(2 * (WALK_TICKS + PAUSE_TICKS))
        self._period = self._script = None

    def at(self, tick):
        x, z, yaw, keys = getattr(self, f"_{self.kind}")(tick)
        glance = math.sin(math.tau * min(tick % GLANCE_PERIOD, GLANCE_TICKS) / GLANCE_TICKS)
        yaw += 60 * glance
        pitch = 10 + 25 * glance * math.cos(self._angle)
        script = self._script_of(tick // PERIOD)
        if script == "drop" and tick % PERIOD < LOOK_DOWN_TICKS:
            pitch = 90
        return Step(x, z, yaw, pitch, keys, SCRIPTS[script].get(tick % PERIOD, ()))

    def _script_of(self, period):
        if period != self._period:
            self._period = period
            self._script = random.Random(f"{self._seed} {period}").choice(CHOICES[self.kind])
        return self._script

    def _stand(self, tick):
        return 0, 0, math.degrees(self._angle), 0

    _stay = _stand

    def _walk(self, tick):
        tick = tick - self._delay
        if tick < 0:
            return 0, 0, -90, 0
        tick %= 2 * (WALK_TICKS + PAUSE_TICKS)
        back, tick = divmod(tick, WALK_TICKS + PAUSE_TICKS)
        way = LANE * min(tick, WALK_TICKS) / WALK_TICKS
        turned = 180 * max(0, tick - WALK_TICKS) / PAUSE_TICKS
        return LANE - way if back else way, 0, (90 if back else -90) + turned, FORWARD if tick < WALK_TICKS else 0

    def _fly(self, tick):
        angle = self._angle + tick * FLYING_SPEED / CIRCLE
        x = CIRCLE * (math.cos(angle) - math.cos(self._angle))
        z = CIRCLE * (math.sin(angle) - math.sin(self._angle))
        return x, z, math.degrees(angle), FORWARD

    def _travel(self, tick):
        """The place where it starts is the one farthest to the east."""
        angle = tick * TRAVELLING_SPEED / self._radius
        return self._radius * (math.cos(angle) - 1), self._radius * math.sin(angle), math.degrees(angle), FORWARD
