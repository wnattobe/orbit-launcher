#!/usr/bin/env python3
"""Fixed-input scroll benchmark for the ORBIT app panel.

The same swipe sequence is used for every variant, so "frames rendered during the gesture"
and "effective fps" stay comparable even though a slower build emits fewer frames.
Frame percentiles are printed next to those, never on their own: a build that renders three
frames of 40 ms must not look better than one that renders sixty frames of 8 ms.

  python tools/scroll_bench.py <tag> [runs]
"""
from __future__ import annotations

import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import icon_bench as ib  # noqa: E402
import frame_timeline as ft  # noqa: E402

# One measured run = slow drags, not flings: the finger stays on the glass for 700 ms, so the
# scroll velocity is close to constant (1 000 px / 0.7 s) and every run covers the same slice of
# the list. Flings were tried first and made run-to-run comparison meaningless, because the
# physics decides the distance and therefore which rows are on screen.
SWIPES = 4
GAP_MS = 260
DURATION_MS = 700
PX = 1000


def cycle(direction: int) -> float:
    started = time.time()
    for _ in range(SWIPES):
        y1 = 1750 if direction > 0 else 1750 - PX
        y2 = y1 - PX if direction > 0 else 1750
        ib.sh("shell input swipe 400 %d 400 %d %d" % (y1, y2, DURATION_MS))
        time.sleep(GAP_MS / 1000.0)
    return time.time() - started


def to_top() -> bool:
    """Returns to the top of the list (its first row starts with A) using fast up-swipes."""
    for _ in range(14):
        ib.sh("shell input swipe 400 900 400 1760 50")
        time.sleep(0.08)
    time.sleep(0.7)
    import vprobe
    labels = [
        (n["desc"] or n["text"] or "")
        for n in vprobe.nodes()
        if (n["desc"] or n["text"]) and 340 < n["y1"] < 420
    ]
    return any(label.startswith("A") for label in labels)


def measure(runs: int = 2) -> dict:
    ib.wake()
    ib.ensure_orbit()
    if not ib.panel_open():
        ib.open_panel()
    time.sleep(1.2)
    out = {"runs": []}
    out["at_top"] = to_top()
    for i in range(runs):
        out["at_top"] = to_top() and out["at_top"]
        ib.broadcast("--ez icons true")
        ib.broadcast("--ez icons_reset true")
        ib.reset_gfx()
        wall = cycle(+1)
        idx, rows = ft.parse(ib.sh("shell dumpsys gfxinfo dev.orbit.launcher framestats"))
        sel = [
            r for r in rows
            if r[idx["IntendedVsync"]] > 0 and r[idx["FrameCompleted"]] > 0
        ]
        total = sorted((r[idx["FrameCompleted"]] - r[idx["IntendedVsync"]]) / 1e6 for r in sel)
        trav = sorted((r[idx["PerformTraversalsStart"]] - r[idx["IntendedVsync"]]) / 1e6 for r in sel)
        gpu = sorted(
            (r[idx["GpuCompleted"]] - r[idx["SwapBuffers"]]) / 1e6
            for r in sel
            if r[idx["GpuCompleted"]] > r[idx["SwapBuffers"]] > 0
        )

        # The framestats ring buffer holds at most 120 frames, so the measured window is
        # "the last N frames", not the wall clock. fps is derived from the frame timestamps.
        span_s = (
            (max(r[idx["IntendedVsync"]] for r in sel) - min(r[idx["IntendedVsync"]] for r in sel)) / 1e9
            if len(sel) > 1 else 0.0
        )

        def p(values, q):
            return round(values[int((len(values) - 1) * q)], 2) if values else None

        out["runs"].append({
            "frames": len(sel),
            "wall_s": round(wall, 2),
            "fps": round(len(sel) / span_s, 1) if span_s else None,
            "span_s": round(span_s, 2),
            "total_p50": p(total, 0.50),
            "total_p90": p(total, 0.90),
            "total_p99": p(total, 0.99),
            "total_max": round(total[-1], 2) if total else None,
            "trav_p50": p(trav, 0.50),
            "trav_p90": p(trav, 0.90),
            "gpu_p50": p(gpu, 0.50),
            "under_16ms_pct": round(100.0 * sum(1 for v in total if v <= 16.7) / len(total), 1) if total else None,
            "under_8ms_pct": round(100.0 * sum(1 for v in total if v <= 8.33) / len(total), 1) if total else None,
        })
    return out


def main() -> int:
    tag = sys.argv[1] if len(sys.argv) > 1 else "scroll"
    runs = int(sys.argv[2]) if len(sys.argv) > 2 else 2
    result = measure(runs)
    path = os.path.join(ib.PERF, "scroll-%s.json" % tag)
    os.makedirs(ib.PERF, exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(result, fh, indent=2)
    for i, run in enumerate(result["runs"]):
        print(
            "run%d frames=%d span=%.2fs fps=%.1f total p50=%.1f p90=%.1f max=%.1f | trav p50=%.1f | gpu p50=%.1f | <=16ms %s%% <=8ms %s%%"
            % (i + 1, run["frames"], run["span_s"], run["fps"], run["total_p50"], run["total_p90"],
               run["total_max"], run["trav_p50"], run["gpu_p50"],
               run["under_16ms_pct"], run["under_8ms_pct"])
        )
    print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
