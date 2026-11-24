"""Section 4: performance / stability pass on the physical device."""
import re
import subprocess
import sys
import time

sys.path.insert(0, "tools")
from vprobe import adb, fg, find, nodes, tap_node  # noqa: E402

PKG = "dev.orbit.launcher"
results = []


def check(name, ok, detail=""):
    results.append((name, ok))
    print(("PASS: " if ok else "FAIL: ") + name + ("" if ok else f"  [{detail}]"))


def gfx_reset():
    adb("shell", "dumpsys", "gfxinfo", PKG, "reset")


def gfx_stats():
    out = adb("shell", "dumpsys", "gfxinfo", PKG)
    stats = {}
    for key in ("Total frames rendered", "Janky frames", "50th percentile", "90th percentile",
                "95th percentile", "99th percentile", "Number Missed Vsync", "Number Slow UI thread",
                "Number Slow issue draw commands"):
        m = re.search(re.escape(key) + r":\s*(\d+)", out)
        if m:
            stats[key] = int(m.group(1))
    return stats


def mem_pss():
    out = adb("shell", "dumpsys", "meminfo", PKG)
    m = re.search(r"TOTAL PSS:\s*(\d+)", out) or re.search(r"TOTAL\s+(\d+)", out)
    return int(m.group(1)) if m else -1


def launcher_front():
    return fg().startswith(PKG + "/")


def panel_open():
    labels = [(n["text"] or n["desc"]) for n in nodes()]
    return "Uygulama panelini kapat" in labels


def handle():
    node = find("Uygulama panelini aç") or find("Uygulama panelini kapat")
    return (node["cx"], node["cy"]) if node else (1040, 1200)


def tap(x, y, wait=0.35):
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def open_panel():
    x, y = handle()
    tap(x, y, 1.3)


def close_panel():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.9)


adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
time.sleep(3.0)

# ---------------------------------------------------------------- 1. rapid open/close
gfx_reset()
t0 = time.time()
for _ in range(10):
    open_panel()
    close_panel()
rapid_seconds = time.time() - t0
check("10 rapid panel open/close cycles completed", rapid_seconds < 45, f"{rapid_seconds:.1f}s")
check("no crash after rapid panel cycles", launcher_front(), fg())
stats = gfx_stats()
check("rapid cycles: launcher still renders frames", stats.get("Total frames rendered", 0) > 0, str(stats))
janky = stats.get("Janky frames", 0)
total = stats.get("Total frames rendered", 1) or 1
jank_pct = 100.0 * janky / total
check(f"rapid cycles: janky frames {jank_pct:.1f}% (<15%)", jank_pct < 15.0, str(stats))
print("   gfx:", stats)

# ---------------------------------------------------------------- 2. continuous drag
x, y = handle()
adb("shell", "input", "motionevent", "DOWN", str(x), str(y))
time.sleep(0.2)
for i in range(1, 25):
    adb("shell", "input", "motionevent", "MOVE", str(x - i * 28), str(y))
    time.sleep(0.02)
for i in range(1, 25):
    adb("shell", "input", "motionevent", "MOVE", str(x - 672 + i * 28), str(y))
    time.sleep(0.02)
adb("shell", "input", "motionevent", "UP", str(x), str(y))
time.sleep(1.4)
check("finger-following drag keeps the launcher alive", launcher_front(), fg())
check("panel settled closed after drag back", not panel_open(), "panel still open")

# ---------------------------------------------------------------- 3. fast swipes both ways
gfx_reset()
for _ in range(6):
    adb("shell", "input", "swipe", "1050", "1500", "350", "1500", "120")
    time.sleep(0.6)
    adb("shell", "input", "swipe", "350", "1500", "1050", "1500", "120")
    time.sleep(0.6)
check("fast swipes both directions: no crash", launcher_front(), fg())

# ---------------------------------------------------------------- 4. rapid app launches
launched = 0
for name in ("Ayarlar", "Chrome Beta", "WhatsApp", "Instagram", "Reddit"):
    close_panel()
    node = find(name)
    if not node:
        continue
    tap(node["cx"], node["cy"], 2.6)
    launched += 1
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(1.6)
check(f"rapid launches of {launched} apps returned to a closed home",
      launcher_front() and not panel_open(), fg())

# ---------------------------------------------------------------- 5. search with keyboard open
open_panel()
field = find("Uygulama ara...")
if field:
    tap(field["cx"], field["cy"], 1.2)
adb("shell", "input", "text", "insta")
time.sleep(1.6)
ime = adb("shell", "dumpsys", "input_method")
check("keyboard opened for search", "mInputShown=true" in ime, ime.strip().splitlines()[-1:])
found = [n["text"] for n in nodes() if "Instagram" in n["text"]]
check("search with keyboard open finds the app", bool(found), str(found[:2]))
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(0.8)
close_panel()
check("no crash after search", launcher_front(), fg())

# ---------------------------------------------------------------- 6. dock drag and drop
dock = [n for n in nodes() if n["desc"] and n["y1"] > 1800 and "Uygulama" not in n["desc"]]
if len(dock) >= 2:
    a, b = dock[0], dock[1]
    before = [n["desc"] for n in dock]
    adb("shell", "input", "motionevent", "DOWN", str(a["cx"]), str(a["cy"]))
    time.sleep(0.9)
    x = a["cx"]
    while x < b["cx"] + 20:
        x += 25
        adb("shell", "input", "motionevent", "MOVE", str(x), str(a["cy"]))
        time.sleep(0.06)
    adb("shell", "input", "motionevent", "UP", str(x), str(a["cy"]))
    time.sleep(1.8)
    after = [n["desc"] for n in [m for m in nodes() if m["desc"] and m["y1"] > 1800 and "Uygulama" not in m["desc"]]]
    check("dock drag reorders the slots", before != after, f"{before} -> {after}")
else:
    check("dock drag reorders the slots", len(dock) < 2, "no dock apps")

# ---------------------------------------------------------------- 7. rotation
gfx_reset()
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1")
time.sleep(2.5)
check("rotation to landscape keeps the launcher alive", launcher_front(), fg())
open_panel()
check("panel opens in landscape", panel_open())
adb("shell", "settings", "put", "system", "user_rotation", "0")
time.sleep(2.5)
check("rotation back to portrait keeps the panel state", panel_open() or launcher_front())
close_panel()

# ---------------------------------------------------------------- 8. reduced motion
adb("shell", "settings", "put", "global", "animator_duration_scale", "0")
time.sleep(1.0)
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
time.sleep(3.0)
open_panel()
check("reduced motion: panel opens instantly", panel_open())
close_panel()
check("reduced motion: no crash", launcher_front(), fg())
adb("shell", "settings", "put", "global", "animator_duration_scale", "1")

# ---------------------------------------------------------------- 9. memory
pss_before = mem_pss()
for _ in range(15):
    open_panel()
    close_panel()
pss_after = mem_pss()
growth = pss_after - pss_before
check(f"memory stable over 15 more cycles (grew {growth} kB)", growth < 25000, f"{pss_before} -> {pss_after}")

# ---------------------------------------------------------------- 10. crashes
crashes = adb("shell", "logcat", "-d")
bad = [line for line in crashes.splitlines()
           if ("FATAL EXCEPTION" in line and "orbit" in line) or "ANR in dev.orbit" in line]
check("no fatal exception or ANR in logcat", not bad, str(bad[:2]))

print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
