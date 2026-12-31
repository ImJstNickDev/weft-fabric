"""Moves this process into the network of a sandboxed test server.

The server has a network of its own that contains nothing but loopback. The players join that network instead of opening a
way into it, so neither side can reach anything else.
"""
import ctypes
import fcntl
import os
import socket

CLONE_NEWUSER, CLONE_NEWNET = 0x10000000, 0x40000000
NS_GET_USERNS = 0xB701  # asks for the user namespace that owns another namespace


def join(pid):
    """Has to run before the first socket is opened and while there is only one thread."""
    if os.readlink("/proc/self/ns/net") == os.readlink(f"/proc/{pid}/ns/net"):
        return  # the server was started without a sandbox
    libc = ctypes.CDLL(None, use_errno=True)
    network = os.open(f"/proc/{pid}/ns/net", os.O_RDONLY)
    owner = fcntl.ioctl(network, NS_GET_USERNS)
    for space, kind in [(owner, CLONE_NEWUSER), (network, CLONE_NEWNET)]:
        if libc.setns(space, kind):
            raise OSError(ctypes.get_errno(), "cannot join the network of the server")
        os.close(space)
    interfaces = [name for _, name in socket.if_nameindex()]
    if interfaces != ["lo"]:
        raise OSError(f"the server can reach more than itself: {interfaces}")
