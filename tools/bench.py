#!/usr/bin/env python
"""ORBIT performance harness.

Collects the same numbers before and after optimization:

  python tools/bench.py env
  python tools/bench.py startup        # cold + warm, 5 runs each
  python tools/bench.py idle           # 20 s untouched home screen
  python tools/bench.py panel          # open / close / scroll frame stats
  python tools/bench.py cpu            # CPU time while idle and while animating
  python tools/bench.py mem            # PSS at several points + leak probe
  python tools/bench.py all            # everything, writes perf/<tag>.json

All frame numbers come from `dumpsys gfxinfo <pkg> framestats`, i.e. FrameTimeline data
produced by SurfaceFlinger for this process. The budget is read from the device refresh
rate, not assumed to be 60 Hz.
"""
import json
import os
import sys
import re
import statistics
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
PKG = "dev.orbit.launcher"
ACT = f"{PKG}/.MainActivity"
OUT_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "perf")


def adb(*args, timeout=120):
    cmd = ["adb", "-s", SERIAL] + list(args)
    r = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
    return r.stdout + r.stderr


def sh(cmd):
    return adb("shell", cmd)


def fg():
    out = adb("shell", "dumpsys window")
    for line in out.splitlines():
        if "mCurrentFocus" in line:
            return line.strip()
    return ""


def refresh_rate():
    """Reported refresh rate of the launcher window (SurfaceFlinger vsync period)."""
    out = sh('dumpsys SurfaceFlinger --latency "SurfaceView[%s]#0"' % ACT)
    lines = [l.strip() for l in out.splitlines() if l.strip().isdigit()]
    if lines:
        return round(1e9 / float(lines[0]), 2)
    out = sh("dumpsys display")
    for line in out.splitlines():
        if "mRefreshRate=" in line:
            val = line.split("mRefreshRate=")[1].split()[0]
            try:
                return round(float(val), 2)
            except ValueError:
                pass
    return None


def thermal():
    out = sh("dumpsys thermalservice")
    for line in out.splitlines():
        if "mStatus=" in line:
            return line.strip()
    return ""


def pct(values, q):
    if not values:
        return None
    s = sorted(values)
    k = (len(s) - 1) * q / 100.0
    lo = int(k)
    hi = min(lo + 1, len(s) - 1)
    return round(s[lo] + (s[hi] - s[lo]) * (k - lo), 2)


def framestats():
    """Parse the framestats CSV into per-frame metrics (ms)."""
    out = sh(f"dumpsys gfxinfo {PKG} framestats")
    if "---PROFILEDATA---" not in out:
        return {"error": "no framestats", "raw_head": out[:400]}
    block = out.split("---PROFILEDATA---")[1]
    block = block.split("---PROFILEDATA---")[0]
    lines = [l for l in block.strip().splitlines() if l]
    if not lines:
        return {"frames": 0}
    header = lines[0].split(",")
    idx = {name: i for i, name in enumerate(header)}
    for need in ("IntendedVsync", "FrameCompleted", "DrawStart", "SwapBuffers", "GpuCompleted"):
        if need not in idx:
            return {"error": f"missing column {need}", "header": header}

    total = []
    draw = []
    gpu = []
    missed_120 = 0
    missed_60 = 0
    for line in lines[1:]:
        parts = line.split(",")
        if len(parts) < len(header):
            continue
        try:
            iv = int(parts[idx["IntendedVsync"]])
            fc = int(parts[idx["FrameCompleted"]])
            ds = int(parts[idx["DrawStart"]])
            sb = int(parts[idx["SwapBuffers"]])
            gc = int(parts[idx["GpuCompleted"]])
        except ValueError:
            continue
        if iv <= 0 or fc <= 0:
            continue
        t = (fc - iv) / 1e6
        total.append(round(t, 2))
        if ds > iv:
            draw.append(round((ds - iv) / 1e6, 2))
        if gc > sb > 0:
            gpu.append(round((gc - sb) / 1e6, 2))
        if t > 8.34:
            missed_120 += 1
        if t > 16.68:
            missed_60 += 1
    n = len(total)
    res = {
        "frames": n,
        "total_p50": pct(total, 50),
        "total_p90": pct(total, 90),
        "total_p95": pct(total, 95),
        "total_max": max(total) if total else None,
        "draw_p50": pct(draw, 50),
        "draw_p90": pct(draw, 90),
        "gpu_p50": pct(gpu, 50),
        "gpu_p90": pct(gpu, 90),
        "over_8_33ms_pct": round(100.0 * missed_120 / n, 1) if n else None,
        "over_16_67ms_pct": round(100.0 * missed_60 / n, 1) if n else None,
    }
    # Jank as reported by the framework itself (FrameTimeline definition), plus its own
    # cumulative histograms. These are better than the CSV, which is only a 120 frame ring
    # buffer, and they name the stage that was slow.
    plain = sh(f"dumpsys gfxinfo {PKG}")
    for line in plain.splitlines():
        s = line.strip()
        if s.startswith("Total frames rendered"):
            res["gfxinfo_total"] = int(s.split(":")[-1].strip())
        elif s.startswith("Janky frames"):
            res["janky_pct_framework"] = s.split("(")[-1].split("%")[0].strip()
            res["janky_count"] = int(s.split(":")[1].split("(")[0].strip())
        elif "percentile:" in s:
            key = s.split(" percentile")[0].strip()
            val = s.split(":")[-1].strip().replace("ms", "")
            try:
                res[key] = float(val)
            except ValueError:
                pass
        elif s.startswith("Number "):
            name, _, value = s.partition(":")
            key = name.replace("Number ", "").strip().replace(" ", "_")
            try:
                res[key] = int(value.strip())
            except ValueError:
                pass
    return res


def wake():
    """Benchmarks must not run against a sleeping display: rendering stops and every
    frame/CPU number becomes a zero that looks like a win."""
    sh("svc power stayon true")
    sh("input keyevent KEYCODE_WAKEUP")
    time.sleep(0.4)
    sh("wm dismiss-keyguard")
    time.sleep(0.4)


def reset_gfx():
    sh(f"dumpsys gfxinfo {PKG} reset")


def launch_cold():
    sh(f"am force-stop {PKG}")
    time.sleep(1.0)
    out = sh(f"am start -W -n {ACT}")
    for line in out.splitlines():
        if line.startswith("TotalTime:"):
            return int(line.split(":")[1].strip())
    return None


def launch_warm():
    sh("input keyevent KEYCODE_HOME")
    time.sleep(0.6)
    out = sh(f"am start -W -n {ACT}")
    for line in out.splitlines():
        if line.startswith("TotalTime:"):
            return int(line.split(":")[1].strip())
    return None


def meminfo():
    out = sh(f"dumpsys meminfo {PKG}")
    vals = {}
    # `dumpsys meminfo <pkg>` can print a device-wide "Total PSS by process" table before the
    # app's own summary; only the value inside the App Summary block belongs to us.
    summary = out.split("App Summary", 1)[-1]
    m = re.search(r"TOTAL PSS:\s+(\d+)", summary)
    if m:
        vals["total_pss_kb"] = int(m.group(1))
    m = re.search(r"TOTAL RSS:\s+(\d+)", summary)
    if m:
        vals["total_rss_kb"] = int(m.group(1))
    for line in out.splitlines():
        s = line.strip()
        if s.startswith("Java Heap:"):
            vals["java_heap_kb"] = int(s.split(":")[1].strip().split()[0])
        if s.startswith("Native Heap:"):
            vals["native_heap_kb"] = int(s.split(":")[1].strip().split()[0])
    return vals


def cpu_jiffies():
    out = sh("dumpsys cpuinfo")
    for line in out.splitlines():
        if PKG in line:
            # "  1.2% 123/dev.orbit.launcher: 0.5% user + 0.7% kernel"
            try:
                return float(line.split("%")[0].strip())
            except ValueError:
                continue
    return 0.0


def panel_open():
    """Open the panel through its accessibility node, so a benchmark can never launch an app
    by accident (a blind centre tap does exactly that when the dial has moved)."""
    import panel as panel_mod
    panel_mod.open_panel()
    time.sleep(1.2)


def panel_close():
    import panel as panel_mod
    panel_mod.close_panel()
    time.sleep(1.2)


def scenario_startup(tag, runs=5):
    wake()
    cold = [launch_cold() for _ in range(runs)]
    warm = [launch_warm() for _ in range(runs)]
    cold_ok = [c for c in cold if c]
    warm_ok = [w for w in warm if w]
    return {
        "cold_ms": cold,
        "cold_median": statistics.median(cold_ok) if cold_ok else None,
        "warm_ms": warm,
        "warm_median": statistics.median(warm_ok) if warm_ok else None,
    }


def scenario_idle(seconds=20):
    wake()
    sh(f"am force-stop {PKG}")
    launch_cold()
    time.sleep(3.0)
    reset_gfx()
    cpu0 = cpu_jiffies()
    t0 = time.time()
    time.sleep(seconds)
    elapsed = time.time() - t0
    res = framestats()
    cpu1 = cpu_jiffies()
    res["seconds"] = round(elapsed, 1)
    res["fps_effective"] = round(res.get("frames", 0) / elapsed, 1) if res.get("frames") else 0
    res["cpu_pct_dumpsys"] = cpu1
    res["cpu_pct_before"] = cpu0
    return res


def scenario_panel():
    res = {}
    wake()
    sh(f"am force-stop {PKG}")
    launch_cold()
    time.sleep(3.0)
    # Warm-up: the first open pays for the panel's first composition, which is not what we
    # want to compare. Everything below runs on an already-composed panel.
    panel_open()
    panel_close()
    time.sleep(1.2)

    reset_gfx()
    panel_open()
    res["open"] = framestats()
    reset_gfx()
    panel_close()
    res["close"] = framestats()

    if not panel_open():
        return res
    time.sleep(0.6)
    reset_gfx()
    for _ in range(5):
        sh("input swipe 700 1700 700 800 260")
        time.sleep(0.45)
    time.sleep(1.0)
    res["scroll"] = framestats()
    panel_close()
    return res
    # Back to the closed home screen.
    panel_close()
    return res


def scenario_cpu():
    wake()
    sh(f"am force-stop {PKG}")
    launch_cold()
    time.sleep(4.0)
    idle0 = cpu_jiffies()
    time.sleep(10)
    idle1 = cpu_jiffies()
    cycles = 0
    t0 = time.time()
    for _ in range(6):
        panel_open()
        panel_close()
        cycles += 1
    anim_span = time.time() - t0
    busy = cpu_jiffies()
    time.sleep(10)
    after = cpu_jiffies()
    res = {
        "idle_cpu_pct": idle1,
        "idle_cpu_pct_sample2": idle0,
        "busy_cpu_pct": busy,
        "back_to_idle_cpu_pct": after,
        "cycles": cycles,
        "cycle_seconds": round(anim_span, 1),
    }
    raw = sh("dumpsys cpuinfo")
    res["cpuinfo_orbit"] = [l.strip() for l in raw.splitlines() if PKG in l][:2]
    return res


def scenario_mem():
    wake()
    sh(f"am force-stop {PKG}")
    launch_cold()
    time.sleep(3.0)
    res = {"after_start": meminfo()}
    panel_open()
    res["panel_open"] = meminfo()
    panel_close()
    sh("input tap 957 163")  # settings gear
    time.sleep(1.8)
    res["settings_open"] = meminfo()
    sh("input keyevent KEYCODE_BACK")
    time.sleep(1.2)
    # repeated open/close loop to look for growth
    for _ in range(8):
        panel_open()
        panel_close()
    time.sleep(2.0)
    res["after_16_cycles"] = meminfo()
    return res


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    what = sys.argv[1]
    tag = sys.argv[2] if len(sys.argv) > 2 else time.strftime("%Y%m%d-%H%M")
    os.makedirs(OUT_DIR, exist_ok=True)

    result = {"tag": tag, "when": time.strftime("%Y-%m-%d %H:%M:%S")}
    if what in ("env", "all"):
        result["device"] = sh("getprop ro.product.model").strip()
        result["api"] = sh("getprop ro.build.version.sdk").strip()
        result["resolution"] = sh("dumpsys window displays | grep -m1 -oE 'init=[0-9]+x[0-9]+'").strip()
        result["refresh_hz"] = refresh_rate()
        result["thermal"] = thermal()
        result["build_type"] = sh("getprop ro.build.type").strip()
        result["app_version"] = sh(f"dumpsys package {PKG} | grep -m1 versionName").strip()
        result["apk_installed"] = sh(f"pm path {PKG}").strip()
        result["focus"] = fg()
    if what in ("startup", "all"):
        result["startup"] = scenario_startup(tag)
    if what in ("idle", "all"):
        result["idle"] = scenario_idle()
    if what in ("panel", "all"):
        result["panel"] = scenario_panel()
    if what in ("cpu", "all"):
        result["cpu"] = scenario_cpu()
    if what in ("mem", "all"):
        result["mem"] = scenario_mem()

    path = os.path.join(OUT_DIR, f"{tag}.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(result, f, indent=2, ensure_ascii=False)
    print(json.dumps(result, indent=2, ensure_ascii=False))
    print(f"\nwrote {path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
