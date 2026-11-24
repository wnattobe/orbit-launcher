import subprocess
import sys
import time

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")


def adb(*args):
    return subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=True).stdout


def fg():
    out = adb("shell", "dumpsys", "activity", "activities")
    for line in out.splitlines():
        if "topResumedActivity" in line:
            return line.strip().split(" ")[-1]
    return "?"


def tap(x, y, label):
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.0)
    print("%-28s -> %s" % (label, fg()))


def swipe(x1, y1, x2, y2, ms, label):
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))
    time.sleep(1.2)
    print("%-28s -> %s" % (label, fg()))


def dump_texts():
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    texts = []
    for chunk in xml.split("<node"):
        if 'text="' in chunk:
            t = chunk.split('text="')[1].split('"')[0]
            if t:
                texts.append(t)
    return texts


adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
time.sleep(2.5)
print("start ->", fg())
tap(957, 163, "open settings")
tap(540, 834, "open Apps section")
print("visible:", dump_texts()[:6])
swipe(540, 1900, 540, 800, 500, "swipe up in apps")
swipe(540, 800, 540, 1900, 500, "swipe down in apps")
tap(540, 1200, "tap blank area")
swipe(540, 1600, 900, 1600, 400, "horizontal swipe")
print("visible:", dump_texts()[:6])
