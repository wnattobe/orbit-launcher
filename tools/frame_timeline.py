#!/usr/bin/env python
"""Frame-timeline forensics for one animation.

Prints how many frames the app produced, over what time span, how many distinct vsyncs they
belong to (i.e. whether the app rendered more than one frame per display refresh), and the
duration distribution.

  python tools/frame_timeline.py            # analyse whatever is currently in the ring buffer
  python tools/frame_timeline.py close      # open/close the panel first, then analyse the close
"""
import collections
import statistics
import sys
import time

sys.path.insert(0, "tools")
import bench  # noqa: E402
import panel as panel_mod  # noqa: E402


def parse(csv_text):
    block = csv_text.split("---PROFILEDATA---")[1].split("---PROFILEDATA---")[0]
    lines = [l.strip() for l in block.strip().splitlines() if l.strip()]
    header = lines[0].split(",")
    idx = {name: i for i, name in enumerate(header)}
    rows = []
    for line in lines[1:]:
        parts = [p for p in line.split(",") if p != ""]
        if len(parts) < len(header) - 1:
            continue
        parts = (parts + ["0"] * len(header))[: len(header)]
        try:
            rows.append([int(float(p)) for p in parts])
        except ValueError:
            continue
    return idx, rows


def report(label):
    out = bench.sh(f"dumpsys gfxinfo {bench.PKG} framestats")
    if "---PROFILEDATA---" not in out:
        print("no framestats")
        return
    idx, rows = parse(out)
    frames = []
    for row in rows:
        iv = row[idx["IntendedVsync"]]
        fc = row[idx["FrameCompleted"]]
        if iv <= 0 or fc <= 0:
            continue
        frames.append(
            {
                "vsync": iv,
                "total": (fc - iv) / 1e6,
                "gpu": (row[idx["GpuCompleted"]] - row[idx["SwapBuffers"]]) / 1e6
                if row[idx["GpuCompleted"]] > row[idx["SwapBuffers"]] > 0
                else None,
            }
        )
    if not frames:
        print(f"{label}: no frames")
        return
    vsyncs = [f["vsync"] for f in frames]
    span = (max(vsyncs) - min(vsyncs)) / 1e6
    per_vsync = collections.Counter(vsyncs)
    totals = sorted(f["total"] for f in frames)
    gpus = [f["gpu"] for f in frames if f["gpu"]]
    print(f"\n=== {label} ===")
    print(f"frames: {len(frames)}  span: {span:.1f} ms  distinct vsyncs: {len(per_vsync)}")
    print(f"frames per 8.33 ms of span: {len(frames) / max(span / 8.33, 0.01):.2f}")
    print(f"max frames sharing one vsync: {max(per_vsync.values())}")
    print(
        "total ms  p50 {:.2f}  p90 {:.2f}  max {:.2f}   over 8.33: {}  over 16.67: {}".format(
            statistics.median(totals),
            totals[int(0.9 * (len(totals) - 1))],
            totals[-1],
            sum(1 for t in totals if t > 8.34),
            sum(1 for t in totals if t > 16.68),
        )
    )
    if gpus:
        gpus.sort()
        print(
            "gpu ms    p50 {:.2f}  p90 {:.2f}  max {:.2f}".format(
                statistics.median(gpus), gpus[int(0.9 * (len(gpus) - 1))], gpus[-1]
            )
        )


def main():
    bench.wake()
    if len(sys.argv) > 1:
        what = sys.argv[1]
        panel_mod.open_panel()
        time.sleep(1.3)
        if what == "idle":
            bench.reset_gfx()
            time.sleep(1.5)
            report("idle with panel open")
            return
        bench.reset_gfx()
        panel_mod.close_panel()
        time.sleep(1.6)
        report("panel close")
        return
    report("ring buffer contents")


if __name__ == "__main__":
    main()
