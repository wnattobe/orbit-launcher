#!/usr/bin/env python3
"""Icon-latency benchmark: what the probe measured, in one place.

Two scenarios, both on the physical device with a fresh process (empty in-memory icon cache):

  cold-scroll   open the panel and drag slowly through the whole list
  fast-fling    open the panel and throw it, the way a user hunting for an app does

For each one it prints the numbers the report quotes: how long a row that is *already visible*
waits for its icon (`demandToIcon`), how long the decode itself takes, how long the queue and
the publication add, and how many times the whole launcher had to recompose.

  python tools/icon_probe_bench.py <tag>
"""
from __future__ import annotations

import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import icon_bench as ib  # noqa: E402


def cold_start() -> None:
    ib.wake()
    ib.sh("shell am force-stop dev.orbit.launcher")
    time.sleep(0.5)
    ib.sh("shell am start -n dev.orbit.launcher/dev.orbit.launcher.MainActivity")
    time.sleep(2.5)
    ib.wake()
    ib.ensure_orbit()
    ib.broadcast("--ez icons true")
    ib.broadcast("--ez on true")


def start_measurement() -> None:
    ib.broadcast("--ez icons_reset true")
    ib.broadcast("--ez reset true")
    time.sleep(0.25)


def slow_drags(count: int = 14) -> None:
    for _ in range(count):
        ib.sh("shell input swipe 400 1750 400 750 700")
        time.sleep(0.25)


def fast_flings(count: int = 10) -> None:
    for _ in range(count):
        ib.sh("shell input swipe 400 1700 400 700 60")
        time.sleep(0.18)


def panel_first_screen() -> dict:
    """How many rows are still waiting for an icon right after the panel opens."""
    start_measurement()
    ib.close_panel()
    time.sleep(0.4)
    ib.open_panel()
    time.sleep(0.35)
    stats = ib.snapshot()
    return {
        "pending_requests": stats.get("queued_now"),
        "decodes": stats.get("decodes"),
        "published": stats.get("published"),
        "demand_to_icon": stats.get("demandToIcon_ms"),
    }


def scenario(kind: str) -> dict:
    cold_start()
    # Reset *before* the panel is opened, so the request timestamps that the queue/publish
    # latencies are measured from are not wiped in the middle of the run.
    if ib.panel_open():
        ib.close_panel()
    time.sleep(0.4)
    start_measurement()
    ib.open_panel()
    time.sleep(0.6)
    started = time.time()
    if kind == "fling":
        fast_flings()
    else:
        slow_drags()
    elapsed = time.time() - started
    icons = ib.snapshot()
    recompose = ib.recompose_snapshot()
    # How many icons are still missing on screen once the gesture stops.
    time.sleep(1.2)
    settled = ib.snapshot()
    return {
        "scenario": kind,
        "seconds": round(elapsed, 2),
        "requests": icons.get("requests"),
        "decodes": icons.get("decodes"),
        "published": icons.get("published"),
        "hit_rate": icons.get("hit_rate"),
        "queue_wait": icons.get("queueWait_ms"),
        "decode": icons.get("decode_ms"),
        "publish_lag": icons.get("publishLag_ms"),
        "demand_to_icon": icons.get("demandToIcon_ms"),
        "queued_peak": icons.get("queued_peak"),
        "recompose": recompose,
        "after_settle": {
            "queued_now": settled.get("queued_now"),
            "demand_to_icon": settled.get("demandToIcon_ms"),
        },
    }


def main() -> int:
    tag = sys.argv[1] if len(sys.argv) > 1 else "probe"
    ib.wake()
    ib.ensure_orbit()
    if not ib.panel_open():
        ib.open_panel()
    result = {
        "first_screen": panel_first_screen(),
        "slow_scroll": scenario("slow"),
        "fast_fling": scenario("fling"),
    }
    os.makedirs(ib.PERF, exist_ok=True)
    path = os.path.join(ib.PERF, "iconprobe-%s.json" % tag)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(result, fh, indent=2)

    def line(name: str, stats: dict) -> str:
        def fmt(key: str) -> str:
            value = stats.get(key) or {}
            if not value:
                return "n=0"
            return "p50=%.1f p90=%.1f max=%.1f (n=%d)" % (
                value["p50"], value["p90"], value["max"], value["n"])
        return (
            "%-11s requests=%s decodes=%s published=%s | demandToIcon %s | decode %s | "
            "queueWait %s | publishLag %s | recompose root=%s home=%s panel=%s rows=%s"
            % (
                name,
                stats.get("requests"), stats.get("decodes"), stats.get("published"),
                fmt("demand_to_icon"), fmt("decode"), fmt("queue_wait"), fmt("publish_lag"),
                stats["recompose"].get("OrbitRoot", 0),
                stats["recompose"].get("OrbitHomeScreen", 0),
                stats["recompose"].get("AppPanel", 0),
                stats["recompose"].get("AppRow", 0),
            )
        )

    print(line("slow", result["slow_scroll"]))
    print(line("fling", result["fast_fling"]))
    first = result["first_screen"]
    print("panel open, first screen: pending=%s decodes=%s published=%s demandToIcon %s"
          % (first["pending_requests"], first["decodes"], first["published"],
             first["demand_to_icon"] or "n=0"))
    print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
