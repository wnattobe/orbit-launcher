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
    hits = all_matches(xml, needle)
    if not hits:
        return None
    return min(hits, key=lambda n: n["y1"]) if topmost else hits[0]


def chips(xml):
    return [n for n in nodes(xml)
            if (n["text"] or n["desc"]) in ("Tümü", "Favoriler", "Son", "Gizli")
            or n["text"] in ("Tümü", "Favoriler", "Son", "Gizli")]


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


def tap_chip(xml, label):
    hits = [n for n in nodes(xml) if (n["text"] or n["desc"]) == label]
    if not hits:
        return False
    tap(*center(hits[0]))
    time.sleep(1.0)
    return True


start_fresh()
open_panel()
xml = dump()

# --- recents filter (Ayarlar was launched in the previous run)
report("Son chip available", tap_chip(xml, "Son"))
xml = dump()
report("recently launched app appears in the Son filter", find(xml, "Ayarlar") is not None)
tap_chip(xml, "Tümü")
xml = dump()

# --- hide an app from the list
def sheet_action(app_name, action, ms=900):
    """Long-press a row, then tap the requested action inside the bottom sheet."""
    xml = dump()
    row = find(xml, app_name, topmost=True)
    if not row:
        return False
    swipe(*center(row), *center(row), ms)
    time.sleep(2.2)
    sheet = dump()
    node = find(sheet, action)
    print("sheet action node:", node)
    print("sheet texts:", [n["text"] or n["desc"] for n in nodes(sheet) if (n["text"] or n["desc"])][:8])
    if not node:
        return False
    tap(*center(node))
    time.sleep(2.2)
    return True


def scroll_top():
    idx = find(dump(), "Alfabetik uygulama indeksi")
    if idx:
        tap(idx["x1"] + 16, idx["y1"] + 14)
        time.sleep(1.6)


scroll_top()
for attempt in range(2):
    if sheet_action("Adobe Photoshop Mix", "Uygulamayı gizle"):
        xml = dump()
        if find(xml, "Adobe Photoshop Mix", topmost=True) is None and any(
            (n["text"] or n["desc"]) == "Gizli" for n in chips(xml)
        ):
            break
report("hidden app disappears from All", find(xml, "Adobe Photoshop Mix", topmost=True) is None)
report("Gizli chip appears once something is hidden", any((n["text"] or n["desc"]) == "Gizli" for n in chips(xml)))

tap_chip(xml, "Gizli")
xml = dump()
report("hidden app is listed under Gizli", find(xml, "Adobe Photoshop Mix") is not None)
row = find(xml, "Adobe Photoshop Mix")
if row:
    swipe(*center(row), *center(row), 900)
    time.sleep(1.8)
    restore = dump()
    node = find(restore, "Gizliden çıkar")
    report("unhide action offered", node is not None)
    if node:
        tap(*center(node))
        time.sleep(2.2)
xml = dump()
report("Gizli chip disappears when nothing is hidden", not any((n["text"] or n["desc"]) == "Gizli" for n in chips(xml)))
report("unhidden app is back in All", find(xml, "Adobe Photoshop Mix", topmost=True) is not None)

# --- status bar / crash check
log = adb("logcat", "-d", "-t", "400").stdout
report("no fatal exceptions in logcat", "FATAL EXCEPTION" not in log and "AndroidRuntime: FATAL" not in log)

adhoc = [n for n in nodes(xml) if (n["text"] or n["desc"]) in ("Tümü", "Favoriler", "Son")]
print("chips:", [(n["text"], n["bounds"] if "bounds" in n else (n["x1"], n["y1"], n["x2"], n["y2"])) for n in adhoc])
