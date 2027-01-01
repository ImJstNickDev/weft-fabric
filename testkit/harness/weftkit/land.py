"""Finds out which chunks a saved world has, without reading them."""
import math

FOLDERS = {"minecraft:overworld": "region", "minecraft:the_nether": "DIM-1/region", "minecraft:the_end": "DIM1/region"}
REGION = 32  # chunks
ENTRY = 4  # bytes in the header of a region file that say where a chunk is, 0 if it is not there


class Land:
    """One dimension of a world."""

    def __init__(self, world, dimension):
        self.folder = world / FOLDERS[dimension]
        self.headers = {}

    def has(self, x, z):
        region = x // REGION, z // REGION
        if region not in self.headers:
            file = self.folder / f"r.{region[0]}.{region[1]}.mca"
            self.headers[region] = file.open("rb").read(ENTRY * REGION * REGION) if file.exists() else b""
        entry = ENTRY * (z % REGION * REGION + x % REGION)
        return any(self.headers[region][entry:entry + ENTRY])

    def circle_through(self, x, z, radii, margin):
        """The centre and the radius of a circle through this block that has nothing but saved chunks around it, this many on each side.

        The first radius that fits is taken. None if there is no such circle.
        """
        for radius in radii:
            for direction in range(16):
                angle = math.tau * direction / 16
                center = x + radius * math.cos(angle), z + radius * math.sin(angle)
                if all(self._is_surrounded(block_x, block_z, margin) for block_x, block_z in points(center, radius)):
                    return center, radius
        return None

    def _is_surrounded(self, block_x, block_z, margin):
        x, z = int(block_x // 16), int(block_z // 16)
        return all(self.has(x + dx, z + dz) for dx in (-margin, 0, margin) for dz in range(-margin, margin + 1)) and all(
            self.has(x + dx, z + dz) for dx in range(-margin, margin + 1) for dz in (-margin, margin))


def points(center, radius, step=16):
    """Points on a circle, this many blocks from one to the next."""
    number = math.ceil(math.tau * radius / step)
    for i in range(number):
        angle = math.tau * i / number
        yield center[0] + radius * math.cos(angle), center[1] + radius * math.sin(angle)
