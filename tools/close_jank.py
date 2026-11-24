#!/usr/bin/env python
"""Panel close-jank harness, scoped to the animation itself.

Why this exists: `dumpsys gfxinfo` counts *everything* the app drew since the last reset, and a
naive close measurement also captures ~2 s of idle ambient ticks (12 fps) after the animation.
That mixes two very different frame populations and makes the jank percentage move with the
measurement window instead of with the animation.

This harness:
  * finds the panel's close button once (accessibility) and then taps it by coordinate, so the
    measured window never contains accessibility dumps;
  * resets the counters and reads them back ~550 ms later — the close animation lasts ~400 ms;
  * repeats the identical cycle N times and reports per-cycle and aggregate numbers.

  python tools/close_jank.py [cycles] [label]

Writes perf/<label>.json when a label is given.
"""
import json
import os
import statistics
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bench  # noqa: E402
import panel as panel_mod  # noqa: E402
import vprobe  # noqa: E402

OUT_DIR = bench.OUT_DIR
ANIMATION_SETTLE_S = 0.55


def close_button():
    for node in vprobe.nodes():
        if (node["desc"] or node["text"]) == "Uygulama panelini kapat":
            return node["cx"], node["cy"]
    return None


def stats(values):
    if not values:
        return None
    values = sorted(values)
    return {
        "n": len(values),
        "p50": round(statistics.median(values), 2),
        "p90": round(values[int(0.9 * (len(values) - 1))], 2),
        "max": round(values[-1], 2),
    }


def main():
    cycles = int(sys.argv[1]) if len(sys.argv) > 1 else 8
    label = sys.argv[2] if len(sys.argv) > 2 else None

    bench.wake()
    bench.sh(f"am force-stop {bench.PKG}")
    bench.launch_cold()
    time.sleep(3.0)

    panel_mod.open_panel()
    time.sleep(1.2)
    point = close_button()
    if point is None:
        print("no close button found")
        return 1
    vprobe.tap(point[0], point[1], "close (warm-up)")
    time.sleep(1.4)

    results = []
    for i in range(cycles):
        panel_mod.open_panel()
        time.sleep(1.1)
        bench.reset_gfx()
        vprobe.adb("shell", "input", "tap", str(point[0]), str(point[1]))
        time.sleep(ANIMATION_SETTLE_S)
        res = bench.framestats()
        results.append(res)
        print(
            f"cycle {i + 1:>2}  frames={res.get('gfxinfo_total', '?'):>3}"
            f"  jank={res.get('janky_pct_framework')}%  p50={res.get('50th')}"
            f"  p90={res.get('90th')}  max={res.get('total_max')}  gpu50={res.get('gpu_p50')}"
            f"  gpu90={res.get('gpu_p90')}"
        )
        time.sleep(0.6)  # let the ambient clock settle before the next open

    jank = [float(r.get("janky_pct_framework", 0)) for r in results]
    total = [r["gfxinfo_total"] for r in results if r.get("gfxinfo_total")]
    summary = {
        "label": label,
        "when": time.strftime("%Y-%m-%d %H:%M:%S"),
        "device": bench.sh("getprop ro.product.model").strip(),
        "cycles": cycles,
        "window": "animation only (~550 ms after the close tap)",
        "jank_median": round(statistics.median(jank), 2),
        "jank_min": round(min(jank), 2),
        "jank_max": round(max(jank), 2),
        "p50_median": statistics.median([r["50th"] for r in results if "50th" in r]),
        "p90_median": statistics.median([r["90th"] for r in results if "90th" in r]),
        "worst_frame": max([r["total_max"] for r in results if "total_max" in r]),
        "gpu_p50_median": statistics.median([r["gpu_p50"] for r in results if "gpu_p50" in r]),
        "gpu_p90_median": statistics.median([r["gpu_p90"] for r in results if "gpu_p90" in r]),
        "frames": stats(total),
        "janky": stats([r["janky_count"] for r in results if "janky_count" in r]),
        "per_cycle": [
            {
                k: r.get(k)
                for k in (
                    "gfxinfo_total",
                    "janky_pct_framework",
                    "janky_count",
                    "50th",
                    "90th",
                    "total_p90",
                    "total_max",
                    "gpu_p50",
                    "gpu_p90",
                )
            }
            for r in results
        ],
    }
    print("\n" + "-" * 78)
    print(
        f"{label or 'run'}: close jank median {summary['jank_median']}% "
        f"({summary['jank_min']}–{summary['jank_max']}), p50 {summary['p50_median']}, "
        f"p90 {summary['p90_median']}, worst {summary['worst_frame']}, "
        f"gpu50 {summary['gpu_p50_median']}, gpu90 {summary['gpu_p90_median']}, "
        f"frames/close {summary['frames']['p50']}, janky/close {summary['janky']['p50']}"
    )
    if label:
        os.makedirs(OUT_DIR, exist_ok=True)
        path = os.path.join(OUT_DIR, f"{label}.json")
        with open(path, "w") as f:
            json.dump(summary, f, indent=2)
        print(f"wrote {path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
