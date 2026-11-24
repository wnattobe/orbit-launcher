"""Section 2: default-HOME behaviour checks (home button, back, panel reset, single entry)."""
import sys
import time

sys.path.insert(0, "tools")
from vprobe import adb, fg, find, nodes, tap_node  # noqa: E402

results = []


def check(name, ok, detail=""):
    results.append((name, ok))
    print(("PASS: " if ok else "FAIL: ") + name + ("" if ok else f"  [{detail}]"))


def panel_open():
    # Filter chips carry their label as a content description (clearAndSetSemantics), so the
    # check has to look at text *or* desc, not text alone.
    labels = [(n["desc"] or n["text"]) for n in nodes()]
    return "Tümü" in labels and "Favoriler" in labels


def launcher_front():
    return fg().startswith("dev.orbit.launcher/")


# 1 --- HOME from another app brings ORBIT back with the panel closed
adb("shell", "am", "start", "-a", "android.settings.SETTINGS")
time.sleep(2.5)
check("another app is in front", not launcher_front(), fg())
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(2.5)
check("Home button opens ORBIT", launcher_front(), fg())
check("panel starts closed after returning", not panel_open())

# 2 --- back closes the panel first
entry = find("Uygulama panelini aç")
if entry:
    tap_node(entry, "open panel", 1.8)
else:
    adb("shell", "input", "tap", "1040", "1200")
    time.sleep(2.0)
check("panel opens on the handle", panel_open())
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1.6)
check("Back closes the panel and stays on home", not panel_open() and launcher_front(), fg())

# 3 --- back on the closed home screen is harmless
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1.2)
check("Back on closed home is a no-op", launcher_front() and not panel_open(), fg())

# 4 --- launch an app, then back returns to a closed home
target = find("Ayarlar")
if target:
    tap_node(target, "launch Settings", 3.0)
    check("app launched from the ring", not launcher_front(), fg())
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(2.2)
    check("returning from an app restores closed home", launcher_front() and not panel_open(), fg())
else:
    check("app launched from the ring", False, "no app icon found")

# 5 --- only one HOME activity comes from ORBIT
acts = adb("shell", "cmd", "package", "query-activities", "-a", "android.intent.action.MAIN",
           "-c", "android.intent.category.HOME")
mine = [line for line in acts.splitlines() if "dev.orbit.launcher" in line and "name=" in line]
check("exactly one HOME entry for ORBIT", len(mine) == 1, str(len(mine)))

print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
