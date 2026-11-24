#!/usr/bin/env python
"""Open/close the ORBIT panel deterministically, for benchmarks and manual probing.

  python tools/panel.py open
  python tools/panel.py close
  python tools/panel.py state

`state` prints `open` or `closed`. The helpers use the accessibility node
("Uygulama çekmecesini aç") instead of guessing screen coordinates, so they cannot
accidentally launch an app the way a blind centre tap can.
"""
import sys
import time

sys.path.insert(0, "tools")
from probe import adb, tap  # noqa: E402
import vprobe  # noqa: E402

action_open = True


def is_open(tries=2):
    """The panel is always composed (only translated off-screen), so its nodes exist either way:
    the state is decided by whether they are inside the visible area."""
    for _ in range(tries):
        for node in vprobe.nodes():
            label = node["desc"] or node["text"]
            if label in ("Uygulama panelini kapat", "Tümü"):
                on_screen = node["x1"] < 1080 and node["x2"] > 0 and node["y1"] < 2400
                return on_screen
        time.sleep(0.3)
    return False


def open_panel():
    global action_open
    action_open = True
    if is_open(1):
        return True
    for node in vprobe.nodes():
        if (node["desc"] or node["text"]) == "Uygulama çekmecesini aç":
            vprobe.tap_node(node, "panel", 1.2 if action_open else 1.1)
            time.sleep(1.2)
            return is_open(3)
    # Fallback: swipe in from the right edge (the documented gesture).
    adb("shell", "input", "swipe", "1040", "1200", "480", "1200", "200")
    time.sleep(1.3)
    return is_open(3)


def close_panel():
    global action_open
    action_open = False
    if not is_open(1):
        return True
    for node in vprobe.nodes():
        if (node["desc"] or node["text"]) == "Uygulama panelini kapat":
            vprobe.tap_node(node, "panel", 1.2 if action_open else 1.1)
            time.sleep(1.1)
            return not is_open(3)
    adb("shell", "input", "swipe", "600", "1200", "1040", "1200", "200")
    time.sleep(1.2)
    return not is_open(2)


def main():
    action = sys.argv[1] if len(sys.argv) > 1 else "state"
    if action == "open":
        ok = open_panel()
        print("open" if ok else "FAILED to open")
        return 0 if ok else 1
    if action == "close":
        ok = close_panel()
        print("closed" if ok else "FAILED to close")
        return 0 if ok else 1
    print("open" if is_open(2) else "closed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
