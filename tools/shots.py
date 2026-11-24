"""Captures a screenshot of every ORBIT settings section plus a text dump of each screen."""
import subprocess
import sys
import time

sys.path.insert(0, "tools")
from probe import adb, bounds_of, fg, tap, texts  # noqa: E402

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
OUT = "docs"


def shot(name):
    png = subprocess.run(
        ["adb", "-s", SERIAL, "exec-out", "screencap", "-p"],
        capture_output=True,
    ).stdout
    path = f"{OUT}/{name}.png"
    with open(path, "wb") as fh:
        fh.write(png)
    return path


def main():
    adb("shell", "am", "force-stop", "dev.orbit.launcher")
    adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
    time.sleep(2.6)
    print(shot("v11-home"))
    tap(957, 163, "open settings", wait=2.0)
    print(shot("v11-settings-hub"))
    hub = texts()
    print("hub rows:", hub)
    sections = [
        ("Görünüm", "v11-settings-appearance"),
        ("Yörünge", "v11-settings-orbit"),
        ("Uygulamalar", "v11-settings-apps"),
        ("Dock", "v11-settings-dock"),
        ("Widget'lar", "v11-settings-widgets"),
        ("Animasyonlar", "v11-settings-animations"),
        ("Hareketler", "v11-settings-gestures"),
        ("ORBIT Hakkında", "v11-settings-about"),
    ]
    for label, name in sections:
        box = bounds_of(label)
        if not box:
            print("missing section:", label)
            continue
        tap(box[0], box[1], label, wait=1.5)
        print(name, shot(name))
        print("  texts:", [t for t in texts() if len(t) > 2][:10])
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(0.9)
    print("fg", fg())


if __name__ == "__main__":
    main()
