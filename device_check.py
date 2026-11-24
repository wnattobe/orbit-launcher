import os
import sys
import re
import subprocess
import time


def adb(*args, timeout=60):
    SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
    return subprocess.run(["adb", "-s", SERIAL] + list(args), capture_output=True, text=True,
                          timeout=timeout, encoding="utf-8", errors="replace")


def dump(name="dump.xml"):
    adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
    adb("pull", "/sdcard/window.xml", name)
    with open(name, encoding="utf-8") as f:
        return f.read()


def nodes(xml):
    out = []
    for m in re.finditer(r"<node[^>]*>", xml):
        n = m.group(0)
        text = re.search(r' text="([^"]*)"', n)
        desc = re.search(r'content-desc="([^"]*)"', n)
        bounds = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if bounds:
            out.append({
                "text": text.group(1) if text else "",
                "desc": desc.group(1) if desc else "",
                "x1": int(bounds.group(1)), "y1": int(bounds.group(2)),
                "x2": int(bounds.group(3)), "y2": int(bounds.group(4)),
            })
    return out


def all_matches(xml, needle):
    return [n for n in nodes(xml) if needle in n["text"] or needle in n["desc"]]


def find(xml, needle, topmost=False):
    # LazyColumn keeps a few rows composed just outside the viewport, and uiautomator reports them
    # with off-screen bounds. They are not visible to the user, so they must not count as a hit.
    hits = [
        n
        for n in all_matches(xml, needle)
        if n["y1"] >= 0 and n["y2"] <= 2400 and n["x2"] > 0
    ]
    if not hits:
        return None
    return min(hits, key=lambda n: n["y1"]) if topmost else hits[0]


def find_panel(xml, needle, topmost=False):
    """Like find(), but only looks inside the right-hand app panel.

    The same app can be on the orbit ring on the home screen (x < 282) and in the panel at the
    same time, so a check about list contents has to ignore the home-screen tiles.
    """
    hits = [n for n in all_matches(xml, needle) if n["x1"] >= 282]
    if not hits:
        return None
    return min(hits, key=lambda n: n["y1"]) if topmost else hits[0]


def center(n):
    return (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2


def tap(x, y):
    adb("shell", "input", "tap", str(x), str(y))


def swipe(x1, y1, x2, y2, ms=300):
    adb("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))


def report(label, ok, extra=""):
    print(("PASS: " if ok else "FAIL: ") + label + (f" [{extra}]" if extra else ""))


def start_fresh():
    adb("shell", "am", "force-stop", "dev.orbit.launcher")
    adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
    time.sleep(4)


def open_panel():
    swipe(1000, 1200, 350, 1200, 350)
    time.sleep(1.2)


def panel_search_field(xml):
    # The panel field is the topmost node with that description; the home pill is near the bottom.
    hits = all_matches(xml, "Uygulama ara")
    return min(hits, key=lambda n: n["y1"]) if hits else None


start_fresh()
open_panel()
xml = dump()

# --- A-Z index: scroll away from A, then jump back with the index
for _ in range(4):
    swipe(600, 1800, 600, 700, 400)
    time.sleep(0.6)
    dump()  # keep uiautomator idle between gestures so the fling settles
xml = dump()
report("list scrolled away from the A section", find_panel(xml, "Adobe Photoshop Mix") is None)

hits = all_matches(xml, "Alfabetik uygulama indeksi")
print("index nodes:", [(h["x1"], h["y1"], h["x2"], h["y2"]) for h in hits])
print("visible texts:", [n["text"] for n in nodes(xml) if n["text"]][:8])
idx = find(xml, "Alfabetik uygulama indeksi")
if idx:
    tap(idx["x1"] + 16, idx["y1"] + 14)  # letter A at the top of the index
    time.sleep(1.6)
    xml = dump()
    print("after tap texts:", [n["text"] for n in nodes(xml) if n["text"]][:8])
rows_after = [n for n in nodes(xml) if n["x1"] >= 282 and 530 < n["y1"] < 950 and (n["text"] or n["desc"])]
first_label = (rows_after[0]["text"] or rows_after[0]["desc"]) if rows_after else ""
report("A-Z index jumps back to the A section", first_label.upper().startswith("A"), first_label)

# --- search filters to the matching app only
field = panel_search_field(xml)
for attempt in range(3):
    tap(*center(field))
    time.sleep(1.2)
    shown = adb("shell", "dumpsys", "input_method").stdout
    if "mInputShown=true" in shown:
        break
adb("shell", "input", "text", "ayar")
time.sleep(1.5)
xml = dump()
report("search 'ayar' shows Ayarlar only", find_panel(xml, "Ayarlar") is not None and find_panel(xml, "Adobe Photoshop Mix") is None)

# --- long press adds a favorite
row = next((n for n in nodes(xml) if "Ayarlar" in (n["text"] or n["desc"]) and n["x1"] >= 282), None)
if row:
    swipe(*center(row), *center(row), 1500)
    time.sleep(1.0)
    sheet = dump()
    report(
        "long press opens the action sheet",
        find(sheet, "Favorilere ekle") is not None or find(sheet, "Favorilerden çıkar") is not None,
    )
    fav = find(sheet, "Favorilere ekle")
    if fav:
        tap(*center(fav))
        time.sleep(1.2)

# --- persistence across a restart
start_fresh()
open_panel()
xml = dump()
chips = [n for n in nodes(xml) if "Favoriler" in (n["text"] or n["desc"])]
report("Favoriler chip is visible", bool(chips))
if chips:
    tap(*center(chips[0]))
    time.sleep(1.0)
    xml = dump()
report("favorite persists after restart", find(xml, "Ayarlar") is not None)

# --- launching from the panel
row = find(xml, "Ayarlar")
if row:
    tap(*center(row))
    time.sleep(3.5)
    xml = dump("dump-launched.xml")
    report("tap launches the app (Settings screen shown)", "com.android.settings" in xml)
    adb("shell", "input", "keyevent", "4")
    time.sleep(2.0)
    xml = dump()
    report("panel closed after returning to the launcher", find(xml, "Uygulama panelini kapat") is None)
