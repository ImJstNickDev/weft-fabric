"""Runs all synthetic players in one process: python3 -m weftclient SETTINGS

SETTINGS is JSON: server (process id), port, seed, channels, players (a list with behaviour and home of each, and the
radius of the circle for one who travels).
Then every line on standard input is a command of Swarm.COMMANDS, and every command is answered with one line of JSON.
"""
import asyncio
import json
import sys
import time

from . import network
from .behaviour import Behaviour
from .player import Player

JOIN_PAUSE = 0.5  # seconds between two players
TICK = 0.05
PATIENCE = 60  # seconds a command waits for the players


class Swarm:
    def __init__(self, settings):
        self.port = settings["port"]
        self.players = [
            Player(number, Behaviour(player["behaviour"], settings["seed"], number, player.get("radius")), player["home"], settings["channels"])
            for number, player in enumerate(settings["players"], 1)
        ]
        self.late = 0.0

    async def tick_forever(self):
        """Every player ticks 20 times per second, each at its own moment, as on separate computers."""
        pause = TICK / len(self.players)
        due = time.monotonic()
        while True:
            for player in self.players:
                due += pause
                wait = due - time.monotonic()
                self.late = max(self.late, -wait)
                await asyncio.sleep(max(0, wait))
                player.tick()

    async def join(self):
        """Returns who did not get into the game, and why."""
        loop = asyncio.get_running_loop()
        for player in self.players:
            await loop.create_connection(lambda: player, "127.0.0.1", self.port)
            await asyncio.sleep(JOIN_PAUSE)
        late = await self._until(lambda player: player.state == "play")
        return {player.name: player.lost or f"still in {player.state}" for player in self.players if player.lost or player in late}

    async def settle(self):
        """Everybody stops and waits until all chunks in view are there. Returns what is missing, by player."""
        for player in self.players:
            player.halt()
        return {player.name: f"{player.missing_chunks()} chunks are missing" for player in await self._until(Player.in_place)}

    async def start(self):
        for player in self.players:
            player.start()

    async def ticks(self):
        """How many ticks of the server have been reported so far."""
        return len(self.players[0].tick_times)

    async def mark(self):
        self.late = 0.0
        for player in self.players:
            player.mark()

    async def report(self):
        return {"late": self.late, "ticks": self.players[0].tick_times, "players": [player.report() for player in self.players]}

    async def leave(self):
        """Returns who did not leave as planned, and why."""
        lost = {player.name: player.lost for player in self.players if player.lost}
        for player in self.players:
            player.leave()
        return lost | {player.name: "the server did not close it" for player in await self._until(lambda player: False)}

    COMMANDS = {"join": join, "settle": settle, "start": start, "ticks": ticks, "mark": mark, "report": report, "leave": leave}

    async def _until(self, condition):
        """Waits until the condition is true for everybody who is still connected. Returns those for whom it never was."""
        deadline = time.monotonic() + PATIENCE
        while True:
            left = [player for player in self.players if not player.lost and not condition(player)]
            if not left or time.monotonic() > deadline:
                return left
            await asyncio.sleep(0.05)

    async def serve(self):
        commands = asyncio.StreamReader()
        await asyncio.get_running_loop().connect_read_pipe(lambda: asyncio.StreamReaderProtocol(commands), sys.stdin)
        ticking = asyncio.create_task(self.tick_forever())
        async for line in commands:
            work = asyncio.create_task(self.COMMANDS[line.decode().strip()](self))
            await asyncio.wait([work, ticking], return_when=asyncio.FIRST_COMPLETED)
            if ticking.done():
                ticking.result()
            print(json.dumps(await work), flush=True)
        ticking.cancel()


def main():
    settings = json.loads(sys.argv[1])
    network.join(settings["server"])
    asyncio.run(Swarm(settings).serve())


if __name__ == "__main__":
    main()
