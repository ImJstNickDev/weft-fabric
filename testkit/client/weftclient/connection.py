"""The connection of one synthetic player: login, configuration, and a count of everything that is sent and received."""
import asyncio
import hashlib
import struct
import uuid

from . import nbt
from .contents import digest
from .packets import CLIENTBOUND, PROTOCOL, SERVERBOUND, SERVERBOUND_ID
from .wire import BadData, Frames, Reader, frame, string, varint

VIEW_DISTANCE = 12  # what the client asks for; the server lowers it to its own setting
REGISTRY_SYNC = "fabric:registry/sync/direct"

# Contents that do not depend on what players and mobs do. Their digests go into the report. Chunks are missing here because
# an anti-xray mod hides ores behind other ores that it picks at random.
COMPARABLE = {"registry_data", "update_enabled_features", "update_tags", "select_known_packs", "custom_payload", "commands", "update_recipes"}


def offline_uuid(name):
    """The id a server in offline mode gives to a name."""
    return uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode()).digest(), version=3)


class Traffic(dict):
    """Packets by state and id: how many, how many bytes on the wire, and the digests of comparable contents."""

    def add(self, key, size):
        entry = self.get(key)
        if entry is None:
            entry = self[key] = [0, 0, set()]
        entry[0] += 1
        entry[1] += size

    def add_digest(self, key, content_digest):
        self[key][2].add(content_digest)

    def report(self, names):
        result = {}
        for (state, identifier, *channel), (count, size, digests) in sorted(self.items()):
            entry = result["/".join([state, names[state][identifier], *channel])] = {"count": count, "bytes": size}
            if digests:
                entry["different"] = len(digests)
                entry["digest"] = hashlib.sha256(b"".join(sorted(digests))).hexdigest()[:16]
        return result


class Connection(asyncio.Protocol):
    """Every packet goes to the method _on_<name of the packet>, if there is one."""

    def __init__(self, name, channels):
        self.name = name
        self.state = "login"
        self.lost = None  # why the connection ended
        self._channels = channels  # of mods, whose data the client says it can take
        self._received, self._sent = Traffic(), Traffic()
        self._arrival = None
        self._frames = Frames()
        self._threshold = None
        self._registries = b""
        self._leaving = False

    def connection_made(self, transport):
        self._transport = transport
        port = transport.get_extra_info("peername")[1]
        transport.write(frame(0, varint(PROTOCOL) + string("localhost") + struct.pack(">H", port) + varint(2), None))  # 2: continue with login
        self.send("hello", string(self.name) + offline_uuid(self.name).bytes)

    def data_received(self, data):
        for packet in self._frames.feed(data):
            self._receive(packet)

    def connection_lost(self, error):
        """Also called by asyncio, with the exception, after an error in data_received()."""
        if self.lost is None:
            self.lost = "left" if self._leaving else repr(error) if error else "closed by the server"

    def leave(self):
        if not self.lost:
            self._leaving = True
            self._transport.write_eof()  # the server closes when it reads the end

    def send(self, name, content=b""):
        if self._leaving:
            return
        identifier = SERVERBOUND_ID[self.state][name]
        data = frame(identifier, content, self._threshold)
        self._sent.add((self.state, identifier), len(data))
        self._transport.write(data)

    def _receive(self, packet):
        try:
            name = CLIENTBOUND[self.state][packet.id]
        except IndexError:
            raise BadData(f"no packet {packet.id} in {self.state}") from None
        key = (self.state, packet.id)
        if name == "custom_payload":
            key = (*key, Reader(packet.content()).string())
        self._received.add(key, packet.wire_size)
        if name in COMPARABLE and REGISTRY_SYNC not in key:
            self._received.add_digest(key, digest(name, packet.content()))
        handler = getattr(self, f"_on_{name}", None)
        if handler:
            handler(packet)

    def mark(self):
        """What comes from now on is counted on its own."""
        self._arrival = self._traffic()
        self._received, self._sent = Traffic(), Traffic()

    def report(self):
        return {"name": self.name, "lost": self.lost, "arrival": self._arrival, "measured": self._traffic()}

    def _traffic(self):
        return {"received": self._received.report(CLIENTBOUND), "sent": self._sent.report(SERVERBOUND)}

    # login

    def _on_hello(self, packet):
        raise BadData("the server wants a real account")

    def _on_login_disconnect(self, packet):
        self.lost = Reader(packet.content()).string()

    def _on_login_compression(self, packet):
        self._threshold = Reader(packet.content()).varint()
        self._frames.compressed = True

    def _on_custom_query(self, packet):
        self.send("custom_query_answer", varint(Reader(packet.content()).varint()) + b"\0")  # not understood, as a vanilla client says

    def _on_login_finished(self, packet):
        self.send("login_acknowledged")
        self.state = "configuration"
        self.send("custom_payload", string("minecraft:brand") + string("fabric"))
        self.send("client_information", string("en_us") + struct.pack(">b", VIEW_DISTANCE) + varint(0) + b"\1\x7f" + varint(1) + b"\0\1" + varint(0))
        self.send("custom_payload", string("minecraft:register") + "\0".join(["c:version", "c:register", REGISTRY_SYNC]).encode())

    # configuration

    def _on_custom_payload(self, packet):
        reader = Reader(packet.content())
        channel = reader.string()
        if channel == "c:version":
            self.send("custom_payload", string(channel) + varint(1) + varint(1))  # a list with one entry
        elif channel == "c:register":
            self.send("custom_payload", string(channel) + varint(1) + string("play") + varint(len(self._channels)) + b"".join(map(string, self._channels)))
        elif channel == REGISTRY_SYNC:
            part = reader.rest()
            self._registries += part
            if not part:  # an empty part ends the list
                self._received.add_digest((self.state, packet.id, channel), digest("registries of fabric", self._registries))
                self.send("custom_payload", string("fabric:registry/sync/complete"))

    def _on_select_known_packs(self, packet):
        self.send("select_known_packs", packet.content())

    def _on_finish_configuration(self, packet):
        self.send("finish_configuration")
        self.state = "play"

    # configuration and play

    def _on_keep_alive(self, packet):
        self.send("keep_alive", packet.content())

    def _on_ping(self, packet):
        self.send("pong", packet.content())

    def _on_disconnect(self, packet):
        self.lost = nbt.read_text(packet.content()) or "kicked without a reason"
