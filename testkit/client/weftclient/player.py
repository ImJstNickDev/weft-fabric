"""One synthetic player: loads chunks, confirms teleports and moves as its behaviour says."""
import struct
import uuid

from .connection import VIEW_DISTANCE, Connection
from .wire import Reader, block_position, varint

CHUNKS_PER_TICK = 20.0  # what the client says it can take; a real one plans 7 ms per tick for chunks
POSITION_REMINDER = 20  # a client that stands still repeats its position after this many ticks
OPERATOR = 1  # number of the player who asks for the length of every server tick; the harness has to make it operator
UP, DOWN = 1, 0


def player_name(number):
    return f"p{number:02d}"


class Player(Connection):
    def __init__(self, number, behaviour, home, channels):
        super().__init__(player_name(number), channels)
        self.tick_times = []
        self._behaviour = behaviour
        self._home = home
        self._corrections = self._deaths = 0
        self._wants_tick_times = number == OPERATOR
        self._target_uuid = uuid.UUID(int=number).bytes  # the harness gives this id to the mob the player may hit
        self._target = None
        self._chunks, self._center, self._radius = set(), (0, 0), 0
        self._level_ready = self._loaded = False
        self._position, self._rotation = (0.0, 0.0, 0.0), (0.0, 0.0)
        self._base = None  # where the path starts; None while the player waits
        self._ticks = self._still = self._sequence = self._keys = 0

    def start(self):
        self._base = self._position
        self._ticks = self._still = 0  # from here on every run sends the same

    def halt(self):
        self._base = None

    def mark(self):
        super().mark()
        self.tick_times.clear()

    def report(self):
        return super().report() | {"behaviour": self._behaviour.kind, "chunks": len(self._chunks), "corrections": self._corrections, "deaths": self._deaths}

    def in_place(self):
        """At home, or wherever the path has led, with everything loaded."""
        at_home = self._ticks > 0 or max(abs(a - b) for a, b in zip(self._position, self._home)) < 0.01
        return self._loaded and at_home and not self.missing_chunks()

    def missing_chunks(self):
        """Chunks in view that have not arrived. The shape is that of the server's ChunkTrackingView."""
        reach = range(-self._radius - 1, self._radius + 2)
        view = ((self._center[0] + x, self._center[1] + z) for x in reach for z in reach if max(0, abs(x) - 2) ** 2 + max(0, abs(z) - 2) ** 2 < self._radius ** 2)
        return sum(chunk not in self._chunks for chunk in view)

    # answers to the server

    def _on_login(self, packet):
        reader = Reader(packet.content())
        reader.take(">i?")
        for _ in range(reader.varint()):
            reader.string()
        reader.varint()
        self._radius = min(VIEW_DISTANCE, reader.varint())
        if self._wants_tick_times:
            self.send("debug_subscription_request", varint(1) + varint(0))  # a list with the first entry of the registry debug_subscription

    def _on_debug_sample(self, packet):
        reader = Reader(packet.content())
        reader.varint()
        whole, tick, _, idle = reader.take(">4q")
        self.tick_times.append((tick, whole - idle))

    def _on_respawn(self, packet):
        self._chunks.clear()
        self._level_ready = self._loaded = False

    def _on_game_event(self, packet):
        if packet.head[0] == 13:  # the server starts to send the chunks around the player
            self._level_ready = True
            self._check_loaded()

    def _on_set_chunk_cache_center(self, packet):
        reader = Reader(packet.head)
        self._center = reader.varint(), reader.varint()

    def _on_level_chunk_with_light(self, packet):
        self._chunks.add(struct.unpack_from(">ii", packet.head))
        self._check_loaded()

    def _on_forget_level_chunk(self, packet):
        z, x = struct.unpack(">ii", packet.head)
        self._chunks.discard((x, z))

    def _on_chunk_batch_finished(self, packet):
        self.send("chunk_batch_received", struct.pack(">f", CHUNKS_PER_TICK))

    def _check_loaded(self):
        if self._level_ready and not self._loaded and (self._position[0] // 16, self._position[2] // 16) in self._chunks:
            self._loaded = True
            self.send("player_loaded")

    def _on_player_position(self, packet):
        reader = Reader(packet.content())
        identifier = reader.varint()
        x, y, z, _, _, _, yaw, pitch, relative = reader.take(">6d2fi")
        before = (*self._position, *self._rotation)
        after = [value + before[bit] * (relative >> bit & 1) for bit, value in enumerate((x, y, z, yaw, pitch))]
        if self._base:
            self._corrections += 1
            self._base = tuple(base + new - old for base, new, old in zip(self._base, after, before))
        self._position, self._rotation = tuple(after[:3]), tuple(after[3:])
        self.send("accept_teleportation", varint(identifier))
        self.send("move_player_pos_rot", struct.pack(">3d2fB", *after, 0))

    def _on_player_abilities(self, packet):
        may_fly, flying = packet.head[0] & 4, packet.head[0] & 2
        if self._behaviour.kind == "fly" and may_fly and not flying:
            self.send("player_abilities", b"\2")

    def _on_set_health(self, packet):
        if struct.unpack_from(">f", packet.head)[0] <= 0:
            self._deaths += 1
            self.send("client_command", varint(0))  # respawn

    def _on_add_entity(self, packet):
        reader = Reader(packet.content())
        identifier = reader.varint()
        if reader.take(">16s")[0] == self._target_uuid:
            self._target = identifier

    # one tick

    def tick(self):
        """Everything a real client sends in one of its 20 ticks per second, in the same order."""
        if self.state != "play" or self.lost:
            return
        position, rotation = self._position, self._rotation
        if self._base and self._loaded:
            step = self._behaviour.at(self._ticks)
            self._ticks += 1
            for name, *arguments in step.actions:
                getattr(self, f"_do_{name}")(*arguments)
            if step.keys != self._keys:
                self._keys = step.keys
                self.send("player_input", bytes([step.keys]))
            position = self._base[0] + step.x, self._base[1], self._base[2] + step.z
            rotation = step.yaw, step.pitch
        self._move(position, rotation)
        self.send("client_tick_end")

    def _move(self, position, rotation):
        self._still += 1
        moved = position != self._position or self._still >= POSITION_REMINDER
        turned = rotation != self._rotation
        ground = bytes([self._behaviour.on_ground])
        if moved and turned:
            self.send("move_player_pos_rot", struct.pack(">3d2f", *position, *rotation) + ground)
        elif moved:
            self.send("move_player_pos", struct.pack(">3d", *position) + ground)
        elif turned:
            self.send("move_player_rot", struct.pack(">2f", *rotation) + ground)
        if moved:
            self._still = 0
        self._position, self._rotation = position, rotation

    def _next_sequence(self):
        self._sequence += 1
        return varint(self._sequence)

    def _do_swing(self):
        self.send("swing", varint(0))

    def _do_slot(self, number):
        self.send("set_carried_item", struct.pack(">h", number))

    def _do_close_inventory(self):
        self.send("container_close", varint(0))

    def _do_attack(self):
        if self._target is not None:
            self.send("interact", varint(self._target) + varint(1) + b"\0")
        self._do_swing()

    def _do_drop(self):
        self.send("player_action", varint(4) + block_position(0, 0, 0) + bytes([DOWN]) + varint(0))
        self._do_swing()

    def _do_use(self):
        self.send("use_item", varint(0) + self._next_sequence() + struct.pack(">2f", *self._rotation))

    def _do_release(self):
        self.send("player_action", varint(5) + block_position(0, 0, 0) + bytes([DOWN]) + varint(0))

    def _workplace(self):
        x, y, z = (int(value // 1) for value in self._base)
        return x + 1, y, z  # next to the player, so that the broken block comes back into the inventory

    def _do_place(self):
        x, y, z = self._workplace()
        self.send("use_item_on", varint(0) + block_position(x, y - 1, z) + varint(UP) + struct.pack(">3f2?", 0.5, 1, 0.5, False, False) + self._next_sequence())
        self._do_swing()

    def _do_dig(self):
        self._dig(0)

    def _do_dug(self):
        self._dig(2)

    def _dig(self, action):
        self.send("player_action", varint(action) + block_position(*self._workplace()) + bytes([UP]) + self._next_sequence())
        self._do_swing()
