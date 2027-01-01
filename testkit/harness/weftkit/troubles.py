"""Finds the lines of a log that say that something went wrong.

A server with hundreds of mods logs errors at every start, and a client even more, above all without a network. So tests do
not ask for a clean log. They ask for no kind of error that stock Fabric does not show too.
"""
import re

TROUBLE = re.compile(
    r"moved too quickly|moved wrongly|was kicked for|that couldn't be processed|Error sending packet|Failed to handle packet|configuration task"
    r"|Rejecting UseItemOnPacket|invalid carried item|attack an invalid entity|while handling in channel|unexpected exception|lost connection: (?!Disconnected)"
)
BAD = re.compile(r"/(?:ERROR|FATAL)\]|^\S*(?:Exception|Error)\b|Caused by:|/WARN\].*(?:[Pp]acket|[Pp]ayload|unknown entity|[Dd]esync|out of (?:order|sync))")
NO_NETWORK = re.compile(r"UnknownHost|mojang\.com|minecraft\.net|minecraftservices|[Cc]onnection available|UnresolvedAddress")


def kinds_of_trouble(text, folder):
    """The first line of each kind. Numbers and the names of threads and objects make no kind of their own."""
    found = {}
    for line in text.replace(str(folder), "").splitlines():
        if (BAD.search(line) or TROUBLE.search(line)) and not NO_NETWORK.search(line):
            message = re.sub(r"^\[[^\]]*\] \[[^\]]*\](?: \([^)]*\))?:? ?", "", line.strip())
            kind = re.sub(r"0x[0-9a-f]+|@[0-9a-f]+|[0-9a-f]{8}-[0-9a-f-]{27}|-?\d+(?:\.\d+)?", "#", message)[:160]
            found.setdefault(kind, line.strip())
    return found
