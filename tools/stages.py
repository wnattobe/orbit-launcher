#!/usr/bin/env python
"""Per-stage breakdown of the last frames from `dumpsys gfxinfo <pkg> framestats`.

Stages (all in ms, relative to IntendedVsync):
  input   : HandleInputStart  - IntendedVsync   (input dispatch)
  anim    : AnimationStart    - HandleInputStart
  trav    : PerformTraversals - AnimationStart  (composition + measure + layout)
  draw    : DrawStart         - PerformTraversals
  record  : SyncQueued        - DrawStart       (issue draw commands)
  sync    : IssueDrawCommands - SyncQueued
  swap    : SwapBuffers       - IssueDrawCommandsStart
  gpu     : GpuCompleted      - SwapBuffers
  latency : FrameCompleted    - IntendedVsync
"""
import statistics
import subprocess
import sys

SERIAL = os.environ.get("ORBIT_SERIAL") or sys.exit("Set ORBIT_SERIAL (no default serial is stored).")
PKG = "dev.orbit.launcher"


def sh(cmd):
    return subprocess.run(
        ["adb", "-s", SERIAL, "shell", cmd], capture_output=True, text=True
    ).stdout


def main():
    out = sh(f"dumpsys gfxinfo {PKG} framestats")
    if "---PROFILEDATA---" not in out:
        print("no framestats")
        return 1
    block = out.split("---PROFILEDATA---")[1].split("---PROFILEDATA---")[0]
    lines = [l for l in block.strip().splitlines() if l]
    header = lines[0].split(",")
    idx = {n: i for i, n in enumerate(header)}

    def t(parts, name):
        try:
            v = int(parts[idx[name]])
            return v
        except (KeyError, ValueError):
            return 0

    stages = {k: [] for k in ("input", "anim", "trav", "draw", "record", "sync", "swap", "gpu", "latency")}
    for line in lines[1:]:
        p = line.split(",")
        if len(p) < len(header):
            continue
        iv = t(p, "IntendedVsync")
        if iv <= 0:
            continue
        hi = t(p, "HandleInputStart")
        an = t(p, "AnimationStart")
        pt = t(p, "PerformTraversalsStart")
        ds = t(p, "DrawStart")
        sq = t(p, "SyncQueued")
        si = t(p, "IssueDrawCommandsStart")
        sb = t(p, "SwapBuffers")
        gc = t(p, "GpuCompleted")
        fc = t(p, "FrameCompleted")
        if hi >= iv:
            stages["input"].append((hi - iv) / 1e6)
        if an >= hi > 0:
            stages["anim"].append((an - hi) / 1e6)
        if pt >= an > 0:
            stages["trav"].append((pt - an) / 1e6)
        if ds >= pt > 0:
            stages["draw"].append((ds - pt) / 1e6)
        if sq >= ds > 0:
            stages["record"].append((sq - ds) / 1e6)
        if si >= sq > 0:
            stages["sync"].append((si - sq) / 1e6)
        if sb >= si > 0:
            stages["swap"].append((sb - si) / 1e6)
        if gc >= sb > 0:
            stages["gpu"].append((gc - sb) / 1e6)
        if fc >= iv:
            stages["latency"].append((fc - iv) / 1e6)

    print(f"{'stage':8s} {'n':>4s} {'p50':>7s} {'p90':>7s} {'max':>7s}")
    for name, values in stages.items():
        if not values:
            continue
        s = sorted(values)
        p50 = statistics.median(s)
        p90 = s[int(0.9 * (len(s) - 1))]
        print(f"{name:8s} {len(s):4d} {p50:7.2f} {p90:7.2f} {max(s):7.2f}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
