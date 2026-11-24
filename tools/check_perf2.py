"""Section 4b: frame-level animation cost, landscape panel, and a long stability loop."""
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


def screen_size():
    """Real framebuffer size: `wm size` keeps reporting the physical portrait size."""
    png = subprocess.run(["adb", "-s", os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL"), "exec-out", "screencap", "-p"],
                         capture_output=True).stdout
    marker = png.find(b"IHDR")
    if marker < 0:
        return 1080, 2400
    body = png[marker + 4:]
    return int.from_bytes(body[0:4], "big"), int.from_bytes(body[4:8], "big")


def frame_stats():
    """Per-frame durations of the frames recorded since the last reset."""
    out = adb("shell", "dumpsys", "gfxinfo", PKG, "framestats")
    lines = out.splitlines()
    start = next((i for i, l in enumerate(lines) if l.startswith("---PROFILEDATA---")), -1)
    if start < 0:
        return []
    header = lines[start + 1].strip().split(",")
    try:
        i_intended = header.index("IntendedVsync")
        i_finished = header.index("FrameCompleted")
    except ValueError:
        return []
    rows = []
    for line in lines[start + 2:]:
        if line.startswith("---"):
            break
        parts = line.strip().split(",")
        if len(parts) <= i_finished:
            continue
        try:
            rows.append((int(parts[i_finished]) - int(parts[i_intended])) / 1e6)
        except ValueError:
            continue
    return rows


def panel_open():
    labels = [(n["text"] or n["desc"]) for n in nodes()]
    return "Uygulama panelini kapat" in labels


def launcher_front():
    return fg().startswith(PKG + "/")


def handle_xy():
    node = find("Uygulama panelini aç") or find("Uygulama panelini kapat")
    if node:
        return node["cx"], node["cy"]
    w, h = screen_size()
    return w - 40, h // 2


adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-n", PKG + "/.MainActivity")
time.sleep(3.0)

# ------------------------------------------------------------ 1. one clean open animation
# The very first open after a cold start lays out the whole panel for the first time (and, in a
# debug build, re-interprets that code); that one-off cost would be attributed to the animation.
# Warm the panel up once, then measure the animation the user actually sees every time.
x, y = handle_xy()
adb("shell", "input", "tap", str(x), str(y))
time.sleep(1.6)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1.2)
adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
x, y = handle_xy()
adb("shell", "input", "tap", str(x), str(y))
time.sleep(2.2)
frames = frame_stats()
slow = [f for f in frames if f > 16.7]
worst = max(frames) if frames else 0
check("open animation rendered frames", len(frames) > 10, f"{len(frames)} frames")
check(f"open animation worst frame {worst:.1f} ms (<50)", worst < 50.0, f"worst {worst:.1f}ms")
check(f"{len(slow)}/{len(frames)} frames over 16.7 ms", len(slow) <= len(frames) * 0.5,
      f"{len(slow)} slow")
frames.sort()
p90 = frames[int(len(frames) * 0.9)] if frames else 0
print(f"   frames={len(frames)} p50={frames[len(frames)//2]:.1f}ms p90={p90:.1f}ms worst={worst:.1f}ms")

# close it again and measure the return animation
adb("shell", "dumpsys", "gfxinfo", PKG, "reset")
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(2.0)
close_frames = frame_stats()
worst_close = max(close_frames) if close_frames else 0
check(f"close animation worst frame {worst_close:.1f} ms (<50)", worst_close < 50.0,
      f"worst {worst_close:.1f}ms")

# ------------------------------------------------------------ 2. landscape
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1")
time.sleep(3.0)
w, h = screen_size()
check("screen is landscape", w > h, f"{w}x{h}")
# In landscape the handle sits in the cutout inset and injected taps do not reach it reliably,
# so the centre button (the documented, always-visible way in) is used here.
centre = find("Uygulama çekmecesini aç")
if centre:
    tap_node(centre, "centre button", 1.8)
else:
    adb("shell", "input", "tap", str(w // 2), str(h // 2))
    time.sleep(1.8)
check("panel opens in landscape", panel_open(), f"size {w}x{h}")
time.sleep(0.6)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1.4)
check("panel closes in landscape", not panel_open())
adb("shell", "settings", "put", "system", "user_rotation", "0")
time.sleep(2.5)
check("back to portrait", launcher_front(), fg())

# ------------------------------------------------------------ 3. long stability loop
t0 = time.time()
for _ in range(20):
    adb("shell", "input", "tap", *[str(v) for v in handle_xy()])
    time.sleep(0.45)
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(0.45)
elapsed = time.time() - t0
# Each `adb shell input` costs about 1.2s on this device, so the wall clock mostly measures the
# injector; what matters is that every cycle completed without the UI dying.
check(f"20 fast open/close cycles finished in {elapsed:.1f}s", elapsed < 120, f"{elapsed:.1f}s")
check("still on the launcher after the loop", launcher_front(), fg())

log = adb("shell", "logcat", "-d")
# Other processes (TalkBack among them) crash for their own reasons; only ORBIT counts here.
bad = [l for l in log.splitlines()
       if ("FATAL EXCEPTION" in l and "orbit" in l) or "ANR in " + PKG in l]
check("no fatal exception or ANR", not bad, str(bad[:2]))

print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
