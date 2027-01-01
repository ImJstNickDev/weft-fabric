"""Runs next to a client inside its sandbox: makes the display, starts the game, and presses the keys it is told to.

usage: hands.py XVFB WIDTHxHEIGHT COMMAND...   then one line per action on stdin, each answered with "done":
  hold KEY SECONDS    tap KEY    turn RIGHT DOWN    wait SECONDS
  click BUTTON SECONDS        in the world, so not if something is open
  slot RIGHT DOWN BUTTON      clicks so far away from the middle of the window
  leave                       closes whatever is open, so that the player can walk

In the world the game puts the pointer back into the middle of its window all the time, so that shows whether something is
open. In the menu of the game the button that leaves the server is in the middle. So nothing is clicked there unless the
player is in the world.
"""
import ctypes
import os
import pathlib
import subprocess
import sys
import time

DISPLAY = ":9"
x11 = ctypes.CDLL("libX11.so.6")
tests = ctypes.CDLL("libXtst.so.6")
x11.XOpenDisplay.restype = ctypes.c_void_p
x11.XStringToKeysym.restype = ctypes.c_ulong
x11.XKeysymToKeycode.argtypes = [ctypes.c_void_p, ctypes.c_ulong]
x11.XFlush.argtypes = [ctypes.c_void_p]
tests.XTestFakeKeyEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
tests.XTestFakeButtonEvent.argtypes = [ctypes.c_void_p, ctypes.c_uint, ctypes.c_int, ctypes.c_ulong]
tests.XTestFakeRelativeMotionEvent.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_ulong]
tests.XTestFakeMotionEvent.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int, ctypes.c_int, ctypes.c_ulong]
x11.XDefaultRootWindow.argtypes = [ctypes.c_void_p]
x11.XDefaultRootWindow.restype = ctypes.c_ulong
x11.XQueryPointer.argtypes = [ctypes.c_void_p, ctypes.c_ulong, *[ctypes.c_void_p] * 7]
x11.XQueryTree.argtypes = [ctypes.c_void_p, ctypes.c_ulong, *[ctypes.c_void_p] * 4]
x11.XGetGeometry.argtypes = [ctypes.c_void_p, ctypes.c_ulong, *[ctypes.c_void_p] * 7]
x11.XSetInputFocus.argtypes = [ctypes.c_void_p, ctypes.c_ulong, ctypes.c_int, ctypes.c_ulong]
x11.XFree.argtypes = [ctypes.c_void_p]
ignore_errors = ctypes.CFUNCTYPE(ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p)(lambda display, error: 0)  # a window may be gone already
x11.XSetErrorHandler(ignore_errors)
LOOK = 1.5  # seconds in which the game has looked at the pointer, even if it draws few pictures


def start_display(program, size):
    socket = pathlib.Path("/tmp/.X11-unix/X9")
    socket.parent.mkdir()
    server = subprocess.Popen([program, DISPLAY, "-screen", "0", size + "x24", "-nolisten", "tcp", "-fbdir", "screen"], stdout=sys.stderr, stderr=sys.stderr, stdin=subprocess.DEVNULL)
    while not socket.exists():
        if server.poll() is not None:
            sys.exit("the display did not start")
        time.sleep(0.1)
    display = None
    while not display:
        display = x11.XOpenDisplay(DISPLAY.encode())
        time.sleep(0.1)
    return display


def press(display, key, seconds):
    code = x11.XKeysymToKeycode(display, x11.XStringToKeysym(key.encode()))
    tests.XTestFakeKeyEvent(display, code, 1, 0)
    x11.XFlush(display)
    time.sleep(seconds)
    tests.XTestFakeKeyEvent(display, code, 0, 0)
    x11.XFlush(display)


def click(display, button, seconds):
    tests.XTestFakeButtonEvent(display, button, 1, 0)
    x11.XFlush(display)
    time.sleep(seconds)
    tests.XTestFakeButtonEvent(display, button, 0, 0)
    x11.XFlush(display)


def turn(display, right, down):
    for _ in range(10):  # the game looks a few times per second
        tests.XTestFakeRelativeMotionEvent(display, right // 10, down // 10, 0)
        x11.XFlush(display)
        time.sleep(0.02)


def pointer(display):
    window, x, y, mask = ctypes.c_ulong(), ctypes.c_int(), ctypes.c_int(), ctypes.c_uint()
    inner = [ctypes.c_int(), ctypes.c_int()]
    x11.XQueryPointer(display, x11.XDefaultRootWindow(display), *(ctypes.byref(value) for value in (window, window, x, y, *inner, mask)))
    return x.value, y.value


def size_of(display, window):
    other, x, y = ctypes.c_ulong(), ctypes.c_int(), ctypes.c_int()
    width, height, border, depth = (ctypes.c_uint() for _ in range(4))
    x11.XGetGeometry(display, window, *(ctypes.byref(value) for value in (other, x, y, width, height, border, depth)))
    return width.value * height.value


def focus(display):
    """Tells the game that its window is the active one. Otherwise it does not take the mouse, and there is nobody else here to tell it."""
    root, parent, children, count = ctypes.c_ulong(), ctypes.c_ulong(), ctypes.POINTER(ctypes.c_ulong)(), ctypes.c_uint()
    x11.XQueryTree(display, x11.XDefaultRootWindow(display), *(ctypes.byref(value) for value in (root, parent, children, count)))
    windows = children[:count.value]
    if windows:
        x11.XFree(children)
        x11.XSetInputFocus(display, max(windows, key=lambda window: size_of(display, window)), 2, 0)  # 2: RevertToParent
        x11.XSync(ctypes.c_void_p(display), 0)


class Hands:
    def __init__(self, display):
        self.display = display
        self.middle = None  # of the window

    def in_world(self):
        """Whether the player can walk, so nothing is open. Turns his head a little."""
        places = set()
        for step in (7, -7):
            x, y = pointer(self.display)
            tests.XTestFakeRelativeMotionEvent(self.display, step, 0, 0)
            x11.XFlush(self.display)
            deadline = time.monotonic() + LOOK
            while pointer(self.display) == (x + step, y):
                if time.monotonic() > deadline:
                    return False
                time.sleep(0.02)
            places.add(pointer(self.display))
        if len(places) == 1:
            self.middle, = places
        return len(places) == 1

    def leave(self):
        focus(self.display)
        for key in ("e", "e", "Escape") * 4:  # the key of the inventory closes most things, but not those in which the player writes
            if self.in_world():
                return
            press(self.display, key, 0.1)
            time.sleep(0.3)

    def click(self, button, seconds):
        if self.in_world():
            click(self.display, button, seconds)

    def slot(self, right, down, button):
        if self.middle and abs(down) > 40:
            tests.XTestFakeMotionEvent(self.display, -1, self.middle[0] + right, self.middle[1] + down, 0)
            x11.XFlush(self.display)
            time.sleep(0.1)
            click(self.display, button, 0.1)


def main():
    program, size, *command = sys.argv[1:]
    display = start_display(program, size)
    hands = Hands(display)
    game = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=sys.stderr, stderr=sys.stderr, env=os.environ)
    for line in sys.stdin:
        action, *words = line.split()
        print("hands:", *pointer(display), line.strip(), file=sys.stderr, flush=True)
        if game.poll() is not None:
            sys.exit(f"the game has ended with code {game.returncode}")
        if action == "hold":
            press(display, words[0], float(words[1]))
        elif action == "tap":
            press(display, words[0], 0.1)
        elif action == "click":
            hands.click(int(words[0]), float(words[1]))
        elif action == "turn":
            turn(display, int(words[0]), int(words[1]))
        elif action == "leave":
            hands.leave()
        elif action == "slot":
            hands.slot(*map(int, words))
        elif action == "wait":
            time.sleep(float(words[0]))
        print("done", flush=True)


if __name__ == "__main__":
    main()
