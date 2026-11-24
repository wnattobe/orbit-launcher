#!/usr/bin/env python
"""Prints the slowest frames from `dumpsys gfxinfo <pkg> framestats` with their stage splits.

Usage: python tools/worst_frames.py [n]
"""
import subprocess
import sys

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
PKG = "dev.orbit.launcher"


def sh(cmd):
    return subprocess.run(
        ["adb", "-s", SERIAL, "shell", cmd], capture_output=True, text=True
    ).stdout


def main():
    n = int(sys.argv[1]) if len(sys.argv) > 1 else 6
    out = sh(f"dumpsys gfxinfo {PKG} framestats")
    if "---PROFILEDATA---" not in out:
        print("no framestats")
        return 1
    block = out.split("---PROFILEDATA---")[1].split("---PROFILEDATA---")[0]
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
    if not rows:
        print("no frame rows")
        return 1

    def t(row, name):
        return row[idx[name]]

    rows.sort(key=lambda r: -t(r, "FrameCompleted") + t(r, "IntendedVsync"))
    print(f"{len(rows)} frames; slowest {n}:")
    print(f"{'idx':>5} {'total':>7} {'input':>7} {'anim':>6} {'trav':>7} {'draw':>6}"
          f" {'record':>7} {'sync':>6} {'swap':>6} {'gpu':>7}  flags")
    for row in rows[:n]:
        total = t(row, "FrameCompleted") - t(row, "IntendedVsync")
        print(
            f"{t(row, 'FrameTimelineVsyncId'):>5} {total/1e6:7.2f}"
            f" {(t(row,'HandleInputStart')-t(row,'IntendedVsync'))/1e6:7.2f}"
            f" {(t(row,'AnimationStart')-t(row,'HandleInputStart'))/1e6:6.2f}"
            f" {(t(row,'PerformTraversalsStart')-t(row,'AnimationStart'))/1e6:7.2f}"
            f" {(t(row,'DrawStart')-t(row,'PerformTraversalsStart'))/1e6:6.2f}"
            f" {(t(row,'SyncQueued')-t(row,'DrawStart'))/1e6:7.2f}"
            f" {(t(row,'IssueDrawCommandsStart')-t(row,'SyncQueued'))/1e6:6.2f}"
            f" {(t(row,'SwapBuffers')-t(row,'IssueDrawCommandsStart'))/1e6:6.2f}"
            f" {(t(row,'GpuCompleted')-t(row,'SwapBuffers'))/1e6:7.2f}"
            f"  {t(row, 'Flags')}"
        )
    return 0


if __name__ == "__main__":
    sys.exit(main())
