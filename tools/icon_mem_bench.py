#!/usr/bin/env python3
"""Icon latency / memory benchmark for the ORBIT app panel (icon memory + fling pass).

Runs the scenarios the optimisation report needs, on the physical device, and writes one JSON
per tag:

    python tools/icon_mem_bench.py <tag> [--runs 20]

Scenarios (each one resets the debug-only IconProbe once, performs N gestures, then reads the
counter block, so the reported percentiles are an aggregate over every sample in the scenario):

    slow        N slow drags from the top of the list (visible behaviour while reading)
    fast        N hard flings from the top of the list (the "outside the prefetch window" case)
    reverse     N pairs: hard fling down, then hard fling straight back up
    jump        N jumps to distant letters through the A-Z index
    cold_fling  N cold starts, panel opened 2.5 s after launch, then one hard fling
    full        one end-to-end traversal of the whole list (all letters)
    disk_cold   icon disk cache deleted, cold start, full traversal
    disk_warm   same traversal again with the disk cache populated

Every scenario also records frame statistics (gfxinfo) and the panel PSS, and the run ends with
the memory checkpoint series (cold start / warm start / panel open / traversal / flings / home /
idle). Nothing here changes the app: it drives the real UI through adb and reads logcat.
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

LIST_X = 400
LIST_TOP = 1750
LIST_BOTTOM = 820


# --------------------------------------------------------------------------- adb plumbing
def sh(cmd: str, timeout: int = 120) -> str:
    if cmd.startswith("shell "):
        args = ["adb", "-s", SERIAL, "shell", cmd[len("shell "):]]
    else:
        args = ["adb", "-s", SERIAL] + cmd.split()
    out = subprocess.run(args, capture_output=True, timeout=timeout,
                         encoding="utf-8", errors="replace")
    return (out.stdout or "") + (out.stderr or "")


def broadcast(*extra: str) -> None:
    sh("shell am broadcast -a dev.orbit.PROBE -p %s %s" % (PKG, " ".join(extra)))


def wake() -> None:
    sh("shell svc power stayon true")
    sh("shell input keyevent KEYCODE_WAKEUP")
    sh("shell wm dismiss-keyguard")
    time.sleep(0.3)


def pss_kb(pkg: str = PKG) -> int | None:
    out = sh("shell dumpsys meminfo %s" % pkg)
    m = re.search(r"TOTAL PSS:\s+(\d+)", out)
    if m:
        return int(m.group(1))
    m = re.search(r"^\s+TOTAL\s+(\d+)", out, re.M)
    return int(m.group(1)) if m else None


# --------------------------------------------------------------------------- probe reading
_NUM = r"([\d.]+)"


def snapshot() -> dict:
    """Broadcast a probe print and parse the icon counter block out of logcat."""
    sh("logcat -c")
    broadcast()
    time.sleep(0.7)
    lines = sh("logcat -d -s OrbitProbe:I").splitlines()
    stats: dict = {"raw": [l.split("icon ", 1)[1] for l in lines if "icon " in l]}
    for line in stats["raw"]:
        m = re.match(r"icons requests=(\d+) decodes=(\d+) published=(\d+)", line)
        if m:
            stats["requests"], stats["decodes"], stats["published"] = map(int, m.groups())
        m = re.match(r"icons cache hits=(\d+) misses=(\d+) hitRate=%s%%" % _NUM, line)
        if m:
            stats["cache"] = {"hits": int(m.group(1)), "misses": int(m.group(2)),
                              "hit_rate": float(m.group(3))}
        m = re.match(r"icons disk hits=(\d+) misses=(\d+) hitRate=%s%%" % _NUM, line)
        if m:
            stats["disk"] = {"hits": int(m.group(1)), "misses": int(m.group(2)),
                             "hit_rate": float(m.group(3))}
        m = re.match(r"icons queued_peak=(\d+) queued_now=(\d+)", line)
        if m:
            stats["queued_peak"], stats["queued_now"] = int(m.group(1)), int(m.group(2))
        m = re.match(
            r"icons (queueWait_ms|decode_ms|publishLag_ms|demandToIcon_ms) n=(\d+) dropped=(\d+) "
            r"p50=%s p90=%s p95=%s p99=%s max=%s" % (_NUM, _NUM, _NUM, _NUM, _NUM), line)
        if m:
            stats[m.group(1)] = {
                "n": int(m.group(2)),
                "p50": float(m.group(4)), "p90": float(m.group(5)),
                "p95": float(m.group(6)), "p99": float(m.group(7)),
                "max": float(m.group(8)),
            }
    return stats


def reset_probe() -> None:
    broadcast("--ez icons true")
    broadcast("--ez icons_reset true")
    time.sleep(0.25)


# --------------------------------------------------------------------------- gestures
def swipe(y1: int, y2: int, ms: int) -> None:
    sh("shell input swipe %d %d %d %d %d" % (LIST_X, y1, LIST_X, y2, ms))


# 30 ms is the shortest duration `input swipe` accepts before the synthetic gesture stops
# producing momentum at all (measured: 50 ms leaves the list almost stationary).
FLING_MS = 30


def fast_fling_down() -> None:
    swipe(LIST_TOP, LIST_BOTTOM, FLING_MS)


def fast_fling_up() -> None:
    swipe(LIST_BOTTOM, LIST_TOP, FLING_MS)


def slow_drag_down() -> None:
    swipe(LIST_TOP, 900, 700)


def to_top() -> None:
    """Scrolls the list back to the first row without being measured."""
    if jump_to_letter("A"):
        time.sleep(0.4)
        return
    for _ in range(8):
        fast_fling_up()
        time.sleep(0.1)
    time.sleep(0.25)


def to_bottom(cycles: int = 14) -> None:
    for _ in range(cycles):
        fast_fling_down()
        time.sleep(0.1)
    time.sleep(0.25)


# --------------------------------------------------------------------------- panel state
def ui_xml() -> str:
    return sh("shell uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml")


def panel_open() -> bool:
    return "Uygulama panelini kapat" in ui_xml()


def open_panel() -> None:
    """Opens through the accessibility node so the tap can never land on an app tile."""
    import sys as _sys
    _sys.path.insert(0, os.path.join(ROOT, "tools"))
    import panel as panel_mod
    if not panel_mod.is_open(2):
        panel_mod.open_panel()
    time.sleep(0.6)


def close_panel() -> None:
    import sys as _sys
    _sys.path.insert(0, os.path.join(ROOT, "tools"))
    import panel as panel_mod
    if panel_mod.is_open(2):
        panel_mod.close_panel()
    time.sleep(0.6)


def jump_to_letter(letter: str) -> bool:
    """Taps [letter] in the A-Z index. Returns False when the index has no such letter."""
    xml = ui_xml()
    for m in re.finditer(r'<node[^>]*text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'
                         % re.escape(letter), xml):
        x = (int(m.group(1)) + int(m.group(3))) // 2
        y = (int(m.group(2)) + int(m.group(4))) // 2
        if x > 900:  # the index lives on the right edge of the panel
            sh("shell input tap %d %d" % (x, y))
            return True
    return False


# --------------------------------------------------------------------------- frames
def reset_gfx() -> None:
    sh("shell dumpsys gfxinfo %s reset" % PKG)


def frames() -> dict:
    """Frame statistics for everything that was drawn since the last reset."""
    import sys as _sys
    _sys.path.insert(0, os.path.join(ROOT, "tools"))
    import frame_timeline as ft
    idx, rows = ft.parse(sh("shell dumpsys gfxinfo %s framestats" % PKG))
    sel = [r for r in rows if r[idx["IntendedVsync"]] > 0 and r[idx["FrameCompleted"]] > 0]

    def pct(values, q):
        if not values:
            return None
        values = sorted(values)
        return round(values[int((len(values) - 1) * q)], 2)

    total = [(r[idx["FrameCompleted"]] - r[idx["IntendedVsync"]]) / 1e6 for r in sel]
    trav = [(r[idx["PerformTraversalsStart"]] - r[idx["IntendedVsync"]]) / 1e6 for r in sel]
    gpu = [(r[idx["GpuCompleted"]] - r[idx["SwapBuffers"]]) / 1e6 for r in sel
           if r[idx["GpuCompleted"]] > r[idx["SwapBuffers"]] > 0]
    span = ((max(r[idx["IntendedVsync"]] for r in sel)
             - min(r[idx["IntendedVsync"]] for r in sel)) / 1e9) if sel else 0.0
    janky = [t for t in total if t > 16.67]
    return {
        "frames": len(sel),
        "fps": round(len(sel) / span, 1) if span else None,
        "total_p50": pct(total, 0.50), "total_p90": pct(total, 0.90),
        "total_max": round(max(total), 2) if total else None,
        "trav_p50": pct(trav, 0.50), "gpu_p50": pct(gpu, 0.50), "gpu_p90": pct(gpu, 0.90),
        "jank_pct": round(len(janky) * 100.0 / len(total), 2) if total else None,
    }


# --------------------------------------------------------------------------- scenarios
def prepare_home() -> None:
    sh("shell input keyevent KEYCODE_HOME")
    time.sleep(0.8)


CLEAR_DISK = False
SETTLE_S = 22.0   # `dumpsys meminfo` is inflated for ~20 s after a start
EARLY = False   # open the panel before the warm-up can finish (harshest case)


def start_cold() -> None:
    sh("shell am force-stop %s" % PKG)
    time.sleep(0.3)
    sh("shell am start -n %s/%s.MainActivity" % (PKG, PKG))
    time.sleep(0.5)
    wake()


def scenario_cold_slow(runs: int) -> dict:
    """Cold process, panel opened before the background warm-up can finish, then a slow drag.

    This is the only way to see visible-row icon latency at all: once the warm-up has run, the
    panel asks for nothing (measured: 0 requests over 20 slow drags), so a warm scenario would
    report a meaningless "no samples".
    """
    per_run = []
    for _ in range(runs):
        wake()
        if CLEAR_DISK:
            clear_disk_cache()
        start_cold()
        time.sleep(0.7 if EARLY else 1.6)
        broadcast("--ez icons true")
        broadcast("--ez icons_reset true")
        time.sleep(0.15)
        open_panel()
        time.sleep(0.15)
        slow_drag_down()
        time.sleep(0.5)
        per_run.append(snapshot())
    stats = aggregate(per_run)
    stats["runs"] = runs
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def scenario_fast(runs: int) -> dict:
    """Warm launcher: a hard fling must not need icon work at all."""
    wake()
    prepare_home()
    open_panel()
    to_top()
    reset_gfx()
    reset_probe()
    for _ in range(runs):
        to_top()
        fast_fling_down()
        time.sleep(0.3)
    stats = snapshot()
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def scenario_reverse(runs: int) -> dict:
    wake()
    prepare_home()
    open_panel()
    to_top()
    reset_gfx()
    reset_probe()
    for _ in range(runs):
        to_top()
        fast_fling_down()
        time.sleep(0.25)
        fast_fling_up()   # the reverse fling, measured like the forward one
        time.sleep(0.25)
    stats = snapshot()
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def scenario_jump(runs: int) -> dict:
    wake()
    prepare_home()
    open_panel()
    to_top()
    reset_gfx()
    letters = ["A", "C", "D", "E", "G", "H", "I", "K", "M", "N", "O", "P", "R", "S", "T", "U",
               "V", "W", "Y", "Z"]
    reset_probe()
    jumped = 0
    for index in range(runs):
        to_top()
        if jump_to_letter(letters[index % len(letters)]):
            jumped += 1
        time.sleep(0.35)
    stats = snapshot()
    stats["jumps"] = jumped
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def scenario_cold_fling(runs: int) -> dict:
    """The hard case: process just started, warm-up still running, user flings immediately."""
    totals = []
    for _ in range(runs):
        wake()
        if CLEAR_DISK:
            clear_disk_cache()
        start_cold()
        time.sleep(0.7 if EARLY else 1.6)   # warm-up starts at 1.5 s
        broadcast("--ez icons true")
        broadcast("--ez icons_reset true")
        time.sleep(0.2)
        open_panel()
        time.sleep(0.2)
        fast_fling_down()
        time.sleep(0.4)
        totals.append(snapshot())
    warm = totals[0]
    stats: dict = {"runs": runs}
    # Aggregate the per-run numbers by taking the worst run and the median run, which is the
    # honest way to combine per-run percentiles without raw samples.
    for key in ("demandToIcon_ms", "queueWait_ms", "decode_ms", "publishLag_ms"):
        values = [t[key] for t in totals if key in t]
        if not values:
            continue
        values.sort(key=lambda v: v["p50"])
        median = values[len(values) // 2]
        stats[key] = {
            "n": sum(v["n"] for v in values),
            "p50_median": median["p50"],
            "p50_worst": values[-1]["p50"],
            "p90_median": sorted(v["p90"] for v in values)[len(values) // 2],
            "max_worst": max(v["max"] for v in values),
        }
    stats["warm_run"] = warm
    stats["pss_kb"] = pss_kb()
    return stats


def scenario_cold_jump(runs: int) -> dict:
    """Cold start, panel opened before warm-up, then a distant jump through the A-Z index.

    This is the scenario the landing-window prediction exists for: the target rows are far
    outside any prefetch window, so their icons have to be decoded while they are already on
    screen. demandToIcon is the number that matters here.
    """
    totals = []
    letters = ["Z", "S", "M", "K", "V", "R", "H", "B"]
    for index in range(runs):
        wake()
        if CLEAR_DISK:
            clear_disk_cache()
        start_cold()
        time.sleep(0.7)
        broadcast("--ez icons true")
        broadcast("--ez icons_reset true")
        time.sleep(0.15)
        open_panel()
        time.sleep(0.15)
        jumped = jump_to_letter(letters[index % len(letters)])
        time.sleep(0.6)
        shot = snapshot()
        shot["jumped"] = jumped
        totals.append(shot)
    stats = aggregate(totals)
    stats["runs"] = runs
    stats["jumps"] = sum(1 for t in totals if t.get("jumped"))
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def aggregate(per_run: list) -> dict:
    """Combines per-run probe snapshots: sums the counters, medians the percentiles."""
    out: dict = {}
    for counter in ("requests", "decodes", "published"):
        out[counter] = sum(run.get(counter, 0) for run in per_run)
    for block in ("cache", "disk"):
        hits = sum(run.get(block, {}).get("hits", 0) for run in per_run)
        misses = sum(run.get(block, {}).get("misses", 0) for run in per_run)
        total = hits + misses
        out[block] = {"hits": hits, "misses": misses,
                      "hit_rate": round(hits * 100.0 / total, 2) if total else 0.0}
    for key in ("demandToIcon_ms", "queueWait_ms", "decode_ms", "publishLag_ms"):
        values = [run[key] for run in per_run if key in run]
        if not values:
            continue
        values.sort(key=lambda v: v["p50"])
        out[key] = {
            "n": sum(v["n"] for v in values),
            "runs": len(values),
            "p50_median": values[len(values) // 2]["p50"],
            "p50_worst": values[-1]["p50"],
            "p90_median": sorted(v["p90"] for v in values)[len(values) // 2],
            "p95_median": sorted(v["p95"] for v in values)[len(values) // 2],
            "max_worst": max(v["max"] for v in values),
        }
    return out


def scenario_full() -> dict:
    wake()
    prepare_home()
    open_panel()
    to_top()
    reset_gfx()
    reset_probe()
    started = time.time()
    for _ in range(24):
        fast_fling_down()
        time.sleep(0.12)
    stats = snapshot()
    stats["wall_seconds"] = round(time.time() - started, 1)
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def clear_disk_cache() -> None:
    sh("shell am force-stop %s" % PKG)
    time.sleep(0.3)
    sh("shell run-as %s sh -c 'rm -rf cache/launcher-icons'" % PKG)
    time.sleep(0.3)


def disk_files() -> int:
    out = sh("shell run-as %s sh -c 'ls cache/launcher-icons | wc -l'" % PKG)
    m = re.search(r"(\d+)", out)
    return int(m.group(1)) if m else -1


def scenario_disk(cold: bool) -> dict:
    if cold:
        clear_disk_cache()
    wake()
    start_cold()
    time.sleep(1.5)
    broadcast("--ez icons true")
    broadcast("--ez icons_reset true")
    time.sleep(0.2)
    open_panel()
    to_top()
    reset_gfx()
    for _ in range(16):
        fast_fling_down()
        time.sleep(0.1)
    stats = snapshot()
    stats["disk_files"] = disk_files()
    stats["frames"] = frames()
    stats["pss_kb"] = pss_kb()
    return stats


def memory_checkpoints() -> dict:
    """PSS at every stage the brief asks for."""
    out: dict = {}
    wake()
    clear_disk_cache()
    start_cold()
    # PSS is inflated for ~20 s after a start on this device (the first samples are 1.5-2x the
    # settled value), so every checkpoint waits for it to settle before reading.
    time.sleep(SETTLE_S)
    out["cold_start"] = pss_kb()

    prepare_home()
    start_cold()
    time.sleep(SETTLE_S)
    out["warm_start"] = pss_kb()

    open_panel()
    time.sleep(1.0)
    out["panel_open"] = pss_kb()

    to_top()
    for _ in range(20):
        fast_fling_down()
        time.sleep(0.1)
    time.sleep(0.8)
    out["after_traversal"] = pss_kb()

    for _ in range(10):
        fast_fling_up()
        time.sleep(0.1)
    for _ in range(10):
        fast_fling_down()
        time.sleep(0.1)
    time.sleep(0.8)
    out["after_flings"] = pss_kb()

    close_panel()
    prepare_home()
    time.sleep(SETTLE_S)
    out["home"] = pss_kb()

    for _ in range(3):
        open_panel()
        close_panel()
    prepare_home()
    time.sleep(SETTLE_S)
    out["idle"] = pss_kb()
    return out


def main() -> int:
    tag = sys.argv[1] if len(sys.argv) > 1 else "icons"
    runs = 20
    if "--runs" in sys.argv:
        runs = int(sys.argv[sys.argv.index("--runs") + 1])
    global CLEAR_DISK, EARLY
    CLEAR_DISK = "--clear-disk" in sys.argv
    EARLY = "--early" in sys.argv
    only = None
    if "--only" in sys.argv:
        only = set(sys.argv[sys.argv.index("--only") + 1].split(","))

    def wanted(name: str) -> bool:
        return only is None or name in only

    wake()
    result: dict = {"tag": tag, "runs": runs, "clear_disk": CLEAR_DISK, "early": EARLY,
                    "when": time.strftime("%Y-%m-%d %H:%M:%S")}

    for name, fn in (
        ("cold_slow", lambda: scenario_cold_slow(min(10, runs))),
        ("fast", lambda: scenario_fast(runs)),
        ("reverse", lambda: scenario_reverse(runs)),
        ("jump", lambda: scenario_jump(max(10, runs // 2))),
        ("cold_jump", lambda: scenario_cold_jump(min(8, runs))),
        ("cold_fling", lambda: scenario_cold_fling(min(10, runs))),
        ("full", scenario_full),
        ("disk_cold", lambda: scenario_disk(True)),
        ("disk_warm", lambda: scenario_disk(False)),
        ("memory", memory_checkpoints),
    ):
        if not wanted(name):
            continue
        print("== %s" % name, flush=True)
        try:
            result[name] = fn()
            summary = {k: v for k, v in result[name].items() if k != "warm_run"}
            print("   ", json.dumps(summary)[:400], flush=True)
        except Exception as error:  # noqa: BLE001 - a benchmark must not hide a failure
            result[name] = {"error": repr(error)}
            print("    FAILED:", repr(error), flush=True)

    os.makedirs(PERF, exist_ok=True)
    path = os.path.join(PERF, "iconmem-%s.json" % tag)
    with open(path, "w", encoding="utf-8") as handle:
        json.dump(result, handle, indent=2, ensure_ascii=False)
    print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
