"""Finds the channels that a client with the same mods announces: python3 -m weftclient.channels SERVER_PID PORT

Some mods refuse players who do not announce their channels, and most send data only to those who do. Every payload type
that mods registered is known to Fabric API inside the server and written down nowhere, so this looks into the memory of a
server that runs with the debug agent of the JVM (jdwp) on PORT. Prints one channel per line.
"""
import socket
import struct
import sys

from . import network
from .wire import Reader


class Jvm:
    """The few commands of the Java Debug Wire Protocol that read fields."""

    def __init__(self, port):
        self._socket = socket.create_connection(("127.0.0.1", port))
        self._socket.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        self._stream = self._socket.makefile("rb")
        self._socket.sendall(b"JDWP-Handshake")
        self._stream.read(14)
        self._number = 0
        self._names = {}
        if set(self._ask(1, 7, b"").take(">5i")) != {8}:
            raise SystemExit("only a 64 bit JVM is supported")

    def _ask(self, group, command, content):
        self._number += 1
        self._socket.sendall(struct.pack(">2I3B", 11 + len(content), self._number, 0, group, command) + content)
        while True:
            length, number, answer, error = struct.unpack(">2IBH", self._stream.read(11))
            content = self._stream.read(length - 11)
            if answer and number == self._number:  # everything else is an event
                if error:
                    raise SystemExit(f"the JVM refuses command {group}.{command} with error {error}")
                return Reader(content)

    def type(self, name):
        """The id of a class that is loaded already."""
        signature = f"L{name};".encode()
        found = self._ask(1, 2, struct.pack(">i", len(signature)) + signature)
        if not found.take(">i")[0]:
            raise SystemExit(f"the server has not loaded {name}")
        return found.take(">BQi")[1]

    def fields(self, kind):
        """The id of each field by its name."""
        answer = self._ask(2, 4, struct.pack(">Q", kind))
        result = {}
        for _ in range(answer.take(">i")[0]):
            field, = answer.take(">Q")
            name, _ = (answer.take(f"{answer.take('>i')[0]}s")[0].decode() for _ in range(2))
            answer.take(">i")
            result[name] = field
        return result

    def static(self, kind, field):
        return self._ask(2, 6, struct.pack(">QiQ", kind, 1, field)).take(">iBQ")[2]

    def get(self, thing, field):
        return self._ask(9, 2, struct.pack(">QiQ", thing, 1, field)).take(">iBQ")[2]

    def text(self, thing):
        return self._ask(10, 1, struct.pack(">Q", thing)).rest()[4:].decode()

    def elements(self, array):
        length, = self._ask(13, 1, struct.pack(">Q", array)).take(">i")
        answer = self._ask(13, 2, struct.pack(">Q2i", array, 0, length))
        answer.take(">Bi")
        return [answer.take(">BQ")[1] for _ in range(length)]


def registered(jvm, group):
    """The channels of one of the lists in Fabric API's PayloadTypeRegistryImpl."""
    registry = jvm.type("net/fabricmc/fabric/impl/networking/PayloadTypeRegistryImpl")
    registry_fields = jvm.fields(registry)
    node_fields = jvm.fields(jvm.type("java/util/HashMap$Node"))
    name_fields = jvm.fields(jvm.type("net/minecraft/class_2960"))  # ResourceLocation
    channels = jvm.get(jvm.static(registry, registry_fields[group]), registry_fields["packetTypes"])
    found = set()
    for node in jvm.elements(jvm.get(channels, jvm.fields(jvm.type("java/util/HashMap"))["table"])):
        while node:
            name = jvm.get(node, node_fields["key"])
            found.add(":".join(jvm.text(jvm.get(name, name_fields[part])) for part in ("field_13353", "field_13355")))  # namespace, path
            node = jvm.get(node, node_fields["next"])
    return found


def main():
    server, port = map(int, sys.argv[1:])
    network.join(server)
    jvm = Jvm(port)
    # A channel that is also used before play belongs to a handshake these players do not take part in. Announcing only its
    # second half has crashed a server.
    print("\n".join(sorted(registered(jvm, "PLAY_S2C") - registered(jvm, "CONFIGURATION_S2C"))))


if __name__ == "__main__":
    main()
