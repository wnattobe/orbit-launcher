#!/usr/bin/env python3
"""Icon-pipeline benchmark for the ORBIT app panel.

Drives the real launcher on the physical device and reads the counters that the debug-only
`IconProbe` publishes through logcat, so the numbers are produced by the code that actually
runs -- not by a model of it.

Usage:
    python tools/icon_bench.py cold <tag>     # force-stop first (empty icon cache)
    python tools/icon_bench.py warm <tag>     # panel already opened once, cache warm
    python tools/icon_bench.py scroll <tag>   # fling through the whole list, measure per frame
    python tools/icon_bench.py frames <tag>   # scroll frame times only (works for any launcher)

Every run writes `perf/icons-<tag>.json`.
"""
from __future__ import annotations

import json
import os
import re
import subprocess
import sys
import time

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
PKG = "dev.orbit.launcher"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PERF = os.path.join(ROOT, "perf")


def sh(cmd: str, timeout: int = 120) -> str:
    if cmd.startswith("shell "):
        args = ["adb", "-s", SERIAL, "shell", cmd[len("shell "):]]
    else:
        args = ["adb", "-s", SERIAL] + cmd.split()
    out = subprocess.run(
        args, capture_output=True, timeout=timeout,
        encoding="utf-8", errors="replace",
    )
    return (out.stdout or "") + (out.stderr or "")


def broadcast(*extra: str) -> None:
    sh("shell am broadcast -a dev.orbit.PROBE -p %s %s" % (PKG, " ".join(extra)))


def clear_log() -> None:
    sh("logcat -c")


def snapshot() -> dict:
    """Broadcast a probe print and parse the icon counters out of logcat."""
    clear_log()
    broadcast()
    time.sleep(0.6)
    lines = sh("logcat -d -s OrbitProbe:I").splitlines()
    stats: dict = {"raw": [l.split("icon ", 1)[1] for l in lines if "icon " in l]}
    for line in stats["raw"]:
        m = re.match(r"icons requests=(\d+) decodes=(\d+) published=(\d+)", line)
        if m:
            stats["requests"], stats["decodes"], stats["published"] = map(int, m.groups())
        m = re.match(r"icons cache hits=(\d+) misses=(\d+) hitRate=([\d.]+)%", line)
        if m:
            stats["hits"], stats["misses"], stats["hit_rate"] = int(m.group(1)), int(m.group(2)), float(m.group(3))
        m = re.match(r"icons queued_peak=(\d+) queued_now=(\d+)", line)
        if m:
            stats["queued_peak"], stats["queued_now"] = int(m.group(1)), int(m.group(2))
        m = re.match(r"icons (queueWait_ms|decode_ms|publishLag_ms|demandToIcon_ms) n=(\d+) dropped=(\d+) "
                     r"p50=([\d.]+) p90=([\d.]+) p99=([\d.]+) max=([\d.]+)", line)
        if m:
            stats[m.group(1)] = {
                "n": int(m.group(2)),
                "dropped": int(m.group(3)),
                "p50": float(m.group(4)),
                "p90": float(m.group(5)),
                "p99": float(m.group(6)),
                "max": float(m.group(7)),
            }
    return stats


def recompose_snapshot() -> dict:
    clear_log()
    broadcast()
    time.sleep(0.6)
    out = {}
    for line in sh("logcat -d -s OrbitProbe:I").splitlines():
        if "recompose " in line:
            payload = line.split("recompose ", 1)[1].strip()
            if "=" in payload:
                key, value = payload.split("=", 1)
                try:
                    out[key] = int(value)
                except ValueError:
                    pass
    return out


def wake() -> None:
    sh("shell svc power stayon true")
    sh("shell input keyevent KEYCODE_WAKEUP")
    sh("shell wm dismiss-keyguard")
    time.sleep(0.4)


def go_home() -> None:
    sh("shell input keyevent KEYCODE_HOME")
    time.sleep(1.2)


def _ui_xml() -> str:
    return sh("shell uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml")


def panel_open() -> bool:
    """The panel is always composed (it is only translated off-screen), so presence of its
    nodes proves nothing: the shared helper checks whether they are inside the visible area."""
    import panel as panel_mod
    return panel_mod.is_open(2)


def open_panel() -> float:
    """Opens the panel through its accessibility node and returns how long that took (ms)."""
    import panel as panel_mod
    if panel_open():
        return 0.0
    started = time.time()
    panel_mod.open_panel()
    return (time.time() - started) * 1000.0


def _legacy_open_panel() -> float:
    nodes = _ui_xml()
    m = None
    for node in re.finditer(r'content-desc="Uygulama çekmecesini aç"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', nodes):
        m = node
    if not m:
        for node in re.finditer(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*content-desc="Uygulama çekmecesini aç"', nodes):
            m = node
    if not m:
        return -1.0
    x = (int(m.group(1)) + int(m.group(3))) // 2
    y = (int(m.group(2)) + int(m.group(4))) // 2
    started = time.time()
    sh("shell input tap %d %d" % (x, y))
    # Wait until the close button exists (the panel is on screen).
    deadline = started + 3.0
    while time.time() < deadline:
        if "Uygulama panelini kapat" in _ui_xml():
            return (time.time() - started) * 1000.0
        time.sleep(0.05)
    return -1.0


def close_panel() -> None:
    import panel as panel_mod
    panel_mod.close_panel()
    return


def _legacy_close_panel() -> None:
    xml = _ui_xml()
    m = re.search(r'content-desc="Uygulama panelini kapat"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m:
        m = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*content-desc="Uygulama panelini kapat"', xml)
    if not m:
        sh("shell input keyevent KEYCODE_BACK")
        return
    x = (int(m.group(1)) + int(m.group(3))) // 2
    y = (int(m.group(2)) + int(m.group(4))) // 2
    sh("shell input tap %d %d" % (x, y))
    time.sleep(0.5)


def reset_gfx(pkg: str = PKG) -> None:
    sh("shell dumpsys gfxinfo %s reset" % pkg)


def framestats(pkg: str = PKG) -> dict:
    raw = sh("shell dumpsys gfxinfo %s framestats" % pkg)
    header = raw.split("---PROFILEDATA---")[0]
    stats = {}
    m = re.search(r"Total frames rendered:\s*(\d+)", header)
    if m:
        stats["total_frames"] = int(m.group(1))
    m = re.search(r"Janky frames:\s*(\d+) \(([\d.]+)%\)", header)
    if m:
        stats["janky_frames"] = int(m.group(1))
        stats["janky_pct"] = float(m.group(2))
    if stats.get("total_frames", 0) == 0:
        stats.pop("50th", None)
    for label, key in (("50th percentile", "50th"), ("90th percentile", "90th"),
                       ("95th percentile", "95th"), ("99th percentile", "99th")):
        m = re.search(label + r":\s*(\d+)ms", header)
        if m:
            stats[key] = int(m.group(1))
    m = re.search(r"Number Slow UI thread:\s*(\d+)", header)
    if m:
        stats["slow_ui"] = int(m.group(1))
    block = raw.split("---PROFILEDATA---")
    if len(block) > 1:
        rows = [r for r in block[1].strip().splitlines() if r and r[0].isdigit()]
        stats["frames_in_buffer"] = len(rows)
    return stats


def swipe(x1: int, y1: int, x2: int, y2: int, duration_ms: int) -> None:
    sh("shell input swipe %d %d %d %d %d" % (x1, y1, x2, y2, duration_ms))


def ensure_orbit() -> None:
    """Brings ORBIT to the front (the benchmark never assumes it is the default home)."""
    out = sh("shell dumpsys activity activities | grep -m1 topResumedActivity")
    if PKG not in out:
        sh("shell am start -n %s/%s.MainActivity" % (PKG, PKG))
        time.sleep(1.0)


def fling_sequence(count: int, direction: str = "down", fast: bool = True) -> None:
    """Scrolls the panel list; down = towards Z, up = towards A.

    The gesture stays clear of the dock (y < 1780) and of the bottom gesture-navigation strip,
    so it never turns into a system "go home" swipe.
    """
    for i in range(count):
        if direction == "down":
            swipe(400, 1750, 400, 820, 60 if fast else 420)
        else:
            swipe(400, 820, 400, 1750, 60 if fast else 420)
        time.sleep(0.12 if fast else 0.5)


def run_cold(tag: str) -> dict:
    wake()
    sh("shell am force-stop %s" % PKG)
    started = time.time()
    sh("shell am start -n %s/%s.MainActivity" % (PKG, PKG), timeout=60)
    # Wait for the launcher window to be the top resumed activity.
    while time.time() - started < 8:
        if "dev.orbit.launcher" in sh("shell dumpsys activity activities | grep topResumedActivity"):
            break
        time.sleep(0.05)
    launch_ms = (time.time() - started) * 1000.0
    time.sleep(1.0)
    # A force-stopped package ignores broadcasts, so the probe is switched on only now.
    broadcast("--ez icons true")
    broadcast("--ez icons_reset true")
    time.sleep(0.3)
    before = snapshot()
    open_ms = open_panel()
    time.sleep(1.2)
    after_open = snapshot()
    result = {
        "mode": "cold",
        "launch_ms": round(launch_ms, 1),
        "panel_open_ms": round(open_ms, 1),
        "before_panel": before,
        "after_panel_open": after_open,
    }
    return result


def run_warm(tag: str) -> dict:
    wake()
    go_home()
    if not panel_open():
        open_ms = open_panel()
    else:
        open_ms = 0.0
    broadcast("--ez icons true")
    broadcast("--ez icons_reset true")
    time.sleep(1.0)
    started = time.time()
    close_panel()
    open_ms2 = open_panel()
    time.sleep(1.5)
    stats = snapshot()
    return {
        "mode": "warm",
        "panel_open_ms": round(open_ms2, 1),
        "reopen_wall_ms": round((time.time() - started) * 1000.0, 1),
        "icons": stats,
    }


def run_scroll(tag: str, fast: bool = True, cycles: int = 6) -> dict:
    wake()
    ensure_orbit()
    if not panel_open():
        open_panel()
    time.sleep(1.5)
    broadcast("--ez icons true")
    broadcast("--ez on true")
    broadcast("--ez icons_reset true")
    broadcast("--ez reset true")
    time.sleep(0.3)
    reset_gfx()
    t0 = time.time()
    for cycle in range(cycles):
        fling_sequence(6, "down", fast)
        fling_sequence(6, "up", fast)
    elapsed = time.time() - t0
    frames = framestats()
    icons = snapshot()
    recompose = recompose_snapshot()
    return {
        "mode": "scroll",
        "fast": fast,
        "cycles": cycles,
        "wall_s": round(elapsed, 2),
        "frames": frames,
        "icons": icons,
        "recompose": recompose,
    }


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    mode = sys.argv[1]
    tag = sys.argv[2] if len(sys.argv) > 2 else mode
    os.makedirs(PERF, exist_ok=True)
    if mode == "cold":
        result = run_cold(tag)
    elif mode == "warm":
        result = run_warm(tag)
    elif mode == "scroll":
        result = run_scroll(tag)
    elif mode == "frames":
        reset_gfx()
        fling_sequence(8, "down", True)
        result = {"mode": "frames", "frames": framestats()}
    else:
        print("unknown mode", mode)
        return 2
    path = os.path.join(PERF, "icons-%s.json" % tag)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(result, fh, indent=2, ensure_ascii=False)
    print(json.dumps(result, indent=2, ensure_ascii=False)[:4000])
    print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
