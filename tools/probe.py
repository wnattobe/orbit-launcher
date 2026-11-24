import sys
import re
import subprocess
import time

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
INTERFERER = "com.wallpaperstudio.app"
APP = "dev.orbit.launcher"


def adb(*args):
    """Run adb and decode as UTF-8 (Windows pipes default to cp1252 and mangle Turkish)."""
    out = subprocess.run(
        ["adb", "-s", SERIAL, *args],
        capture_output=True,
    ).stdout
    return out.decode("utf-8", "replace")


PKG_RE = re.compile(r"ActivityRecord\{\S+ u\d+ ([\w.]+)/")


def fg():
    """Package that currently owns the input focus (empty string when it cannot be parsed)."""
    for line in adb("shell", "dumpsys", "window").splitlines():
        if "mCurrentFocus" in line:
            m = re.search(r"Window\{\S+ u\d+ ([\w.]+)/", line)
            return m.group(1) if m else ""
    return ""


def ours():
    return fg() == APP


def calm():
    """The wallpaper app on this device relaunches itself; keep the test surface clean."""
    if not ours():
        adb("shell", "am", "force-stop", INTERFERER)
        adb("shell", "am", "start", "-n", APP + "/.MainActivity")
        time.sleep(1.5)
        return True
    return False


def _do(cmd, label, settle):
    for attempt in range(3):
        calm()
        adb(*cmd)
        time.sleep(settle)
        if ours():
            print("%-30s -> ok" % label)
            return True
        print("%-30s -> lost focus, retry %d" % (label, attempt + 1))
    print("%-30s -> FAILED" % label)
    return False


def tap(x, y, label, wait=1.0):
    return _do(("shell", "input", "tap", str(x), str(y)), label, wait)


def swipe(x1, y1, x2, y2, ms, label):
    return _do(("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms)), label, 1.2)


def key(code, label):
    return _do(("shell", "input", "keyevent", code), label, 1.0)


def _xml():
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb("shell", "cat", "/sdcard/ui.xml")


def texts():
    out = []
    for chunk in _xml().split("<node"):
        if 'text="' in chunk:
            t = chunk.split('text="')[1].split('"')[0]
            if t:
                out.append(t)
    return out


def bounds_of(target, contains=False):
    """Center (x, y) of the first node whose text matches, plus its raw bounds string."""
    xml = _xml()
    for chunk in xml.split("<node"):
        if 'text="' not in chunk or 'bounds="' not in chunk:
            continue
        t = chunk.split('text="')[1].split('"')[0]
        hit = (target in t) if contains else (t == target)
        if not hit:
            continue
        raw = chunk.split('bounds="')[1].split('"')[0]
        nums = [int(v) for v in raw.replace("][", ",").strip("[]").split(",")]
        return (nums[0] + nums[2]) // 2, (nums[1] + nums[3]) // 2, raw
    return None
