import asyncio
import struct
import unittest
import uuid

from weftclient import nbt
from weftclient.__main__ import Swarm
from weftclient.behaviour import CHOICES, SCRIPTS, Behaviour
from weftclient.connection import offline_uuid
from weftclient.packets import CLIENTBOUND, SERVERBOUND
from weftclient.player import Player
from weftclient.wire import Frames, Reader, frame, string, varint

THRESHOLD = 256


class Server:
    """Stands in for the network and the server: takes what the player sends and lets a test send packets."""

    def __init__(self, player):
        self.player = player
        self.state = "login"
        self.closed = False
        self._frames = Frames()
        self._sent = []
        player.connection_made(self)

    def get_extra_info(self, _):
        return "127.0.0.1", 25565

    def write(self, data):
        self._sent += self._frames.feed(data)

    def write_eof(self):
        self.closed = True

    def send(self, name, content=b""):
        self.player.data_received(frame(CLIENTBOUND[self.state].index(name), content, THRESHOLD if self._frames.compressed else None))

    def answers(self):
        """The packets that came since the last call, by name."""
        packets, self._sent = self._sent, []
        return [(SERVERBOUND[self.state][packet.id], packet.content()) for packet in packets]

    def log_in(self):
        self._sent.clear()
        self.send("login_compression", varint(THRESHOLD))
        self._frames.compressed = True
        self.send("login_finished", bytes(16) + string(self.player.name) + varint(0))
        acknowledged, *self._sent = self._sent
        self.state = "configuration"
        return SERVERBOUND["login"][acknowledged.id], self.answers()

    def start_playing(self):
        self.log_in()
        self.send("finish_configuration")
        self.answers()
        self.state = "play"
        self.send("login", struct.pack(">i?", 1, False) + varint(1) + string("minecraft:overworld") + varint(20) + varint(6) + varint(4) + bytes(40))
        self.send("set_chunk_cache_center", varint(0) + varint(-1))

    def teleport(self, x, y, z, relative=0, number=7):
        self.send("player_position", varint(number) + struct.pack(">6d2fi", x, y, z, 0, 0, 0, 90, 10, relative))

    def chunk(self, x, z):
        self.send("level_chunk_with_light", struct.pack(">ii", x, z) + bytes(3000))


def new_player(kind="stand", number=1):
    return Player(number, Behaviour(kind, 1, number), (0.5, -60, -9.5), ["mod:one", "mod:two"])


class Protocol(unittest.TestCase):
    def setUp(self):
        self.player = new_player()
        self.server = Server(self.player)

    def test_handshake(self):
        handshake, hello = self.server._sent
        reader = Reader(handshake.content())
        self.assertEqual((reader.varint(), reader.string(), reader.take(">H"), reader.varint()), (773, "localhost", (25565,), 2))
        self.assertEqual(hello.content(), string("p01") + offline_uuid("p01").bytes)

    def test_offline_uuid(self):
        self.assertEqual(offline_uuid("p01").version, 3)
        self.assertEqual(offline_uuid("p01").hex[:8], "8a7fbd6f")  # the server gave this id to the same name

    def test_configuration_of_fabric(self):
        login, first = self.server.log_in()
        self.assertEqual(login, "login_acknowledged")
        self.assertEqual([name for name, _ in first], ["custom_payload", "client_information", "custom_payload"])
        self.assertEqual(first[2][1], string("minecraft:register") + b"c:version\0c:register\0fabric:registry/sync/direct")  # has to be there before the pong
        self.server.send("ping", b"\0\xfa\xb7\x1c")
        self.server.send("custom_payload", string("c:version") + varint(1) + varint(1))
        self.server.send("custom_payload", string("c:register") + varint(1) + string("play") + varint(0))
        registries = varint(1) + string("") + varint(1) + string("block") + b"\0" + varint(1) + string("mod") + varint(1) + varint(0) + varint(1) + string("a")
        self.server.send("custom_payload", string("fabric:registry/sync/direct") + registries[:10])
        self.server.send("custom_payload", string("fabric:registry/sync/direct") + registries[10:])
        self.server.send("custom_payload", string("fabric:registry/sync/direct"))
        self.server.send("select_known_packs", varint(1) + string("minecraft") + string("core") + string("1.21.10"))
        self.server.send("finish_configuration")
        self.assertEqual(self.server.answers(), [
            ("pong", b"\0\xfa\xb7\x1c"),
            ("custom_payload", string("c:version") + varint(1) + varint(1)),
            ("custom_payload", string("c:register") + varint(1) + string("play") + varint(2) + string("mod:one") + string("mod:two")),
            ("custom_payload", string("fabric:registry/sync/complete")),
            ("select_known_packs", varint(1) + string("minecraft") + string("core") + string("1.21.10")),
            ("finish_configuration", b""),
        ])

    def test_arrival(self):
        self.server.start_playing()
        self.server.answers()
        self.server.teleport(0.5, -60, -9.5)
        self.assertEqual(self.server.answers(), [("accept_teleportation", varint(7)), ("move_player_pos_rot", struct.pack(">3d2fB", 0.5, -60, -9.5, 90, 10, 0))])
        self.server.send("game_event", b"\x0d" + bytes(4))
        self.server.chunk(1, 1)
        self.assertEqual(self.server.answers(), [])
        self.server.chunk(0, -1)
        self.server.send("chunk_batch_finished", varint(2))
        self.assertEqual([name for name, _ in self.server.answers()], ["player_loaded", "chunk_batch_received"])
        self.assertEqual(self.player.missing_chunks(), 211)
        self.assertFalse(self.player.in_place())
        for x in range(-7, 8):
            for z in range(-8, 7):
                self.server.chunk(x, z)
        self.assertTrue(self.player.in_place())
        self.server.send("forget_level_chunk", struct.pack(">ii", 0, 3))
        self.assertEqual(self.player.missing_chunks(), 1)

    def test_answers_while_playing(self):
        self.server.start_playing()
        self.server.answers()
        self.server.send("keep_alive", bytes(range(8)))
        self.server.send("ping", b"\0\0\0\5")
        self.server.send("set_health", struct.pack(">f", 0) + varint(20) + bytes(4))
        self.server.send("sound", bytes(20))
        self.assertEqual(self.server.answers(), [("keep_alive", bytes(range(8))), ("pong", b"\0\0\0\5"), ("client_command", b"\0")])
        self.assertEqual(self.player.report()["deaths"], 1)

    def test_relative_teleport_moves_the_path(self):
        self.server.start_playing()
        self.server.teleport(10, 64, 10)
        self.player.start()
        self.server.teleport(1, 0, -1, relative=0b00111)
        self.assertEqual((self.player._position, self.player._base, self.player.report()["corrections"]), ((11, 64, 9), (11, 64, 9), 1))

    def test_only_a_known_mob_is_attacked(self):
        self.server.start_playing()
        self.server.answers()
        self.player._do_attack()
        self.assertEqual([name for name, _ in self.server.answers()], ["swing"])
        self.server.send("add_entity", varint(77) + uuid.UUID(int=2).bytes + bytes(40))
        self.server.send("add_entity", varint(300) + uuid.UUID(int=1).bytes + bytes(40))
        self.player._do_attack()
        self.assertEqual(self.server.answers()[0], ("interact", varint(300) + b"\1\0"))

    def test_counters(self):
        self.server.start_playing()
        for content in (b"same", b"same", b"other"):
            self.server.send("commands", content)
        self.player.mark()
        self.server.send("sound", bytes(20))
        report = self.player.report()
        commands = report["arrival"]["received"]["play/commands"]
        self.assertEqual((commands["count"], commands["different"]), (3, 2))
        self.assertEqual(report["measured"]["received"], {"play/sound": {"count": 1, "bytes": 23}})

    def test_reason_of_a_kick(self):
        self.server.start_playing()
        self.server.send("disconnect", b"\x0a" + nbt.write({"text": "bye"})[3:])
        self.player.connection_lost(None)
        self.assertEqual(self.player.lost, "bye")

    def test_kick_without_a_reason(self):
        self.server.start_playing()
        self.server.send("disconnect", b"\x08\0\0")
        self.assertTrue(self.player.lost)

    def test_leaving(self):
        self.server.start_playing()
        self.server.answers()
        self.player.leave()
        self.server.send("keep_alive", bytes(8))
        self.player.tick()
        self.assertTrue(self.server.closed)
        self.assertEqual(self.server.answers(), [])


class Joining(unittest.IsolatedAsyncioTestCase):
    async def test_who_is_refused_and_why(self):
        def packet(state, name, content=b""):
            return frame(CLIENTBOUND[state].index(name), content, None)
        refused = packet("login", "login_disconnect", string("no room"))
        welcome = packet("login", "login_finished", bytes(16) + string("p01") + varint(0)) + packet("configuration", "finish_configuration")
        answers = [welcome, refused]

        async def serve(reader, writer):
            answer = answers.pop(0)
            writer.write(answer)
            if answer == welcome:
                await reader.read()  # until the player leaves
            writer.close()

        server = await asyncio.start_server(serve, "127.0.0.1", 0)
        self.addCleanup(server.close)
        player = {"behaviour": "stand", "home": [0, 0, 0]}
        swarm = Swarm({"port": server.sockets[0].getsockname()[1], "seed": 1, "channels": [], "players": [player, player]})
        self.assertEqual(await swarm.join(), {"p02": "no room"})
        self.assertEqual(await swarm.leave(), {"p02": "no room"})


class Ticks(unittest.TestCase):
    def play(self, kind, ticks, number=1, waiting=0):
        player = new_player(kind, number)
        server = Server(player)
        server.start_playing()
        server.teleport(0.5, -60, -9.5)
        server.send("game_event", b"\x0d" + bytes(4))
        server.chunk(0, -1)
        for _ in range(waiting):
            player.tick()
        server.answers()
        player.start()
        result = []
        for _ in range(ticks):
            player.tick()
            result.append(server.answers())
        return result

    def test_same_seed_same_packets(self):
        """Also when a player had to wait longer for the start than in the other run."""
        for kind in CHOICES:
            self.assertEqual(self.play(kind, 3000), self.play(kind, 3000, waiting=7))
            self.assertNotEqual(self.play(kind, 500), self.play(kind, 500, number=2))

    def test_every_tick_ends_with_its_end(self):
        for sent in self.play("walk", 500):
            self.assertEqual(sent[-1], ("client_tick_end", b""))
            self.assertLessEqual(sum(name.startswith("move_player") for name, _ in sent), 1)

    def test_position_is_repeated(self):
        waits = "".join("x" if any(name in ("move_player_pos", "move_player_pos_rot") for name, _ in sent) else "." for sent in self.play("stand", 200))
        self.assertEqual(waits, ("." * 19 + "x") * 10)


class Behaviours(unittest.TestCase):
    def test_speed_and_area(self):
        for kind, fastest in [("stand", 0), ("stay", 0), ("walk", 0.2159), ("fly", 0.55), ("travel", 1.601)]:
            for number in range(1, 6):
                behaviour = Behaviour(kind, 1, number, radius=320)
                steps = [behaviour.at(tick) for tick in range(4000)]
                self.assertEqual((steps[0].x, steps[0].z), (0, 0))
                self.assertLessEqual(max(((b.x - a.x) ** 2 + (b.z - a.z) ** 2) ** 0.5 for a, b in zip(steps, steps[1:])), fastest)
                self.assertTrue(all(-90 <= step.pitch <= 90 for step in steps))
                if kind == "walk":
                    self.assertTrue(all(0 <= step.x <= 48 and step.z == 0 for step in steps))
                    self.assertEqual(max(step.x for step in steps), 48)
                if kind == "travel":
                    self.assertTrue(all(abs((step.x + 320) ** 2 + step.z ** 2 - 320 ** 2) < 1 for step in steps))
                    self.assertLess(min(step.x for step in steps), -639)

    def test_every_action_happens(self):
        done = {action[0] for number in range(10) for tick in range(4000) for action in Behaviour("stand", 1, number).at(tick).actions}
        self.assertEqual(done, {action[0] for script in SCRIPTS.values() for actions in script.values() for action in actions})
        for name in done:
            self.assertTrue(hasattr(Player, f"_do_{name}"))
