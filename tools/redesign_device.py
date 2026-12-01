"""S22-only UI inspection. Never falls back to another attached Android device."""
import argparse
import json
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from contextlib import contextmanager

SERIAL = "R5CT90ERNCD"
PACKAGE = "dev.orbit.launcher"
ROOT = Path(__file__).resolve().parents[1]


def adb(*args):
    result = subprocess.run(["adb", "-s", SERIAL, *map(str, args)], capture_output=True)
    if result.returncode:
        raise RuntimeError(result.stderr.decode("utf-8", "replace") or result.stdout.decode("utf-8", "replace"))
    return result.stdout


def hierarchy():
    adb("shell", "uiautomator", "dump", "/sdcard/orbit-redesign-ui.xml")
    raw = adb("shell", "cat", "/sdcard/orbit-redesign-ui.xml")
    return raw, ET.fromstring(raw)


def nodes():
    return list(hierarchy()[1].iter("node"))


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(label, contains=False):
    visible = nodes()
    # A query can equal an app label. Prefer the labelled row over editable search text.
    for key in ("content-desc", "text"):
        for n in visible:
            value = n.get(key, "")
            if label in value if contains else label == value:
                return n
    raise AssertionError(f"Visible UI target not found: {label!r}")


def tap(label, contains=False, hold=False):
    x, y = center(find(label, contains))
    if hold:
        adb("shell", "input", "swipe", x, y, x, y, 750)
    else:
        adb("shell", "input", "tap", x, y)
    time.sleep(0.5)


def reveal(label, contains=False, limit=8):
    """Scroll the current content until a sufficiently visible target is available."""
    for attempt in range(limit + 1):
        try:
            target = find(label, contains)
            bounds = list(map(int, re.findall(r"\d+", target.get("bounds", ""))))
            if len(bounds) == 4 and bounds[3] - bounds[1] >= 45 and bounds[1] < 2130:
                return target
        except AssertionError:
            pass
        if attempt < limit:
            adb("shell", "input", "swipe", 520, 1870, 520, 900, 380)
            time.sleep(0.25)
    raise AssertionError(f"Could not reveal {label!r}")


def start_fresh():
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "am", "start", "-n", PACKAGE + "/.MainActivity")
    time.sleep(1)


def open_route(title):
    start_fresh()
    tap("ORBIT ayarlarını aç")
    reveal(title, contains=True)
    tap(title, contains=True)


@contextmanager
def preserved_preferences(name):
    """Restore exact DataStore bytes after a bounded reversible test."""
    path = ROOT / "review" / "redesign" / "device" / (name + "-preferences.pb")
    original = adb("exec-out", "run-as", PACKAGE, "cat", "files/datastore/orbit_settings.preferences_pb")
    path.write_bytes(original)
    try:
        yield
    finally:
        adb("shell", "am", "start", "-a", "android.settings.SETTINGS")
        adb("shell", "am", "force-stop", PACKAGE)
        adb("push", path, "/data/local/tmp/orbit-restore.pb")
        adb("shell", "run-as", PACKAGE, "cp", "/data/local/tmp/orbit-restore.pb", "files/datastore/orbit_settings.preferences_pb")
        restored = adb("exec-out", "run-as", PACKAGE, "cat", "files/datastore/orbit_settings.preferences_pb")
        assert restored == original, "Preference safety restore did not match"
        adb("shell", "rm", "/data/local/tmp/orbit-restore.pb")
        start_fresh()


def snapshot(name):
    folder = ROOT / "review" / "redesign" / "device"
    folder.mkdir(parents=True, exist_ok=True)
    raw, tree = hierarchy()
    (folder / f"{name}.xml").write_bytes(raw)
    (folder / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))
    return [dict(text=n.get("text"), description=n.get("content-desc"), bounds=n.get("bounds"),
                 selected=n.get("selected"), checked=n.get("checked"))
            for n in tree.iter("node") if n.get("text") or n.get("content-desc")]


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("action", choices=["snapshot", "tap", "hold", "back", "home", "scroll", "up", "text"])
    p.add_argument("value", nargs="?", default="screen")
    p.add_argument("--contains", action="store_true")
    args = p.parse_args()
    if args.action == "snapshot":
        print(json.dumps(snapshot(args.value), ensure_ascii=True, indent=2))
    elif args.action in ("tap", "hold"):
        tap(args.value, args.contains, args.action == "hold")
    elif args.action in ("back", "home"):
        adb("shell", "input", "keyevent", "KEYCODE_" + args.action.upper())
    elif args.action == "scroll":
        adb("shell", "input", "swipe", 530, 1880, 530, 700, 450)
    elif args.action == "up":
        adb("shell", "input", "swipe", 530, 650, 530, 1840, 450)
    else:
        adb("shell", "input", "text", args.value)
