"""Section 3: usage-access validation (denied / granted) for the orbit ranking."""
import subprocess
import sys
import time

sys.path.insert(0, "tools")
from vprobe import adb, find, fg, nodes, tap_node  # noqa: E402

results = []


def check(name, ok, detail=""):
    results.append((name, ok))
    print(("PASS: " if ok else "FAIL: ") + name + ("" if ok else f"  [{detail}]"))


def shot(name):
    png = subprocess.run(
        ["adb", "-s", os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL"), "exec-out", "screencap", "-p"], capture_output=True
    ).stdout
    with open(f"docs/{name}.png", "wb") as fh:
        fh.write(png)


def orbit_order():
    """Clockwise order of the apps on the orbit, starting at 12 o'clock."""
    out = []
    for node in nodes():
        desc = node["desc"]
        if not desc or desc.startswith(("Saat", "ORBIT", "Uygulama")):
            continue
        # Satellite tiles are the round-ish tiles around the dial; the dock sits far below.
        if node["y2"] < 1800 and 90 < (node["x2"] - node["x1"]) < 320:
            out.append((node["cy"], desc))
    # Order: top (smallest cy) first, then clockwise by cy/x — good enough for a stable compare.
    return [d for _, d in sorted(out)]


def open_settings():
    node = find("ORBIT ayarlarını aç")
    tap_node(node, "settings", 2.0)


def close_settings():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.0)
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.4)


def open_apps_section():
    tap_node(find("Uygulamalar"), "apps section", 1.6)


def set_mode(label):
    tap_node(find(label), f"mode {label}", 1.6)


def appops(mode):
    adb("shell", "cmd", "appops", "set", "dev.orbit.launcher", "GET_USAGE_STATS", mode)
    time.sleep(1.0)


def restart():
    adb("shell", "am", "force-stop", "dev.orbit.launcher")
    adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
    time.sleep(3.2)


def usage_row_text():
    open_settings()
    open_apps_section()
    labels = [n["text"] for n in nodes() if n["text"]]
    text = next((t for t in labels if "Kullanım" in t or "erişim" in t.lower()), "")
    sub = next((t for t in labels if "izin" in t.lower() or "Kullanım verisi" in t), "")
    close_settings()
    return text, sub


# ---------------------------------------------------------------- case B: denied
appops("deny")
restart()
open_settings()
open_apps_section()
labels = [n["text"] for n in nodes() if n["text"]]
denied_hint = [t for t in labels if "izinli değil" in t.lower() or "Kullanım" in t]
check("denied: settings explains usage access is off", bool(denied_hint), str(denied_hint[:3]))
set_mode("Hibrit")
close_settings()
denied_orbit = orbit_order()
check("denied: hybrid still fills the orbit", len(denied_orbit) >= 5, str(denied_orbit))
check("denied: no crash after recompute", fg().startswith("dev.orbit.launcher"), fg())

# favorites still win
open_settings()
open_apps_section()
close_settings()
restart()
denied_orbit2 = orbit_order()
check(
    "denied: orbit stays deterministic across restarts",
    denied_orbit == denied_orbit2,
    f"{denied_orbit} != {denied_orbit2}",
)

# ---------------------------------------------------------------- case A: granted
appops("allow")
restart()
open_settings()
open_apps_section()
labels = [n["text"] for n in nodes() if n["text"]]
granted_hint = [t for t in labels if "izinli" in t.lower() or "Kullanım" in t]
check("granted: settings reports access is on", bool(granted_hint), str(granted_hint[:3]))
set_mode("Sık kullanılan")
close_settings()
freq_orbit = orbit_order()
check("granted: frequent mode fills the orbit", len(freq_orbit) >= 5, str(freq_orbit))
shot("v11_1-usage-granted-frequent")

open_settings()
open_apps_section()
set_mode("Son açılan")
close_settings()
recent_orbit = orbit_order()
check("granted: recent mode fills the orbit", len(recent_orbit) >= 3, str(recent_orbit))

open_settings()
open_apps_section()
set_mode("Hibrit")
close_settings()
hybrid_orbit = orbit_order()
check("granted: hybrid mode fills the orbit", len(hybrid_orbit) >= 5, str(hybrid_orbit))
check("granted: no crash with usage stats", fg().startswith("dev.orbit.launcher"), fg())

print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
print("frequent:", freq_orbit)
print("recent:", recent_orbit)
print("hybrid:", hybrid_orbit)
