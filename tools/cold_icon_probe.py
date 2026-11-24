"""Harshest-case icon latency probe: cold process, empty disk cache, panel opened early.

Run: python tools/cold_icon_probe.py <outname> [--early 0.7] [--fling|--jump Z]
Prints the probe snapshot and saves a screenshot next to the other docs shots.
"""
import os
import subprocess
import sys
import time

import icon_mem_bench as bench


def main() -> int:
    name = sys.argv[1] if len(sys.argv) > 1 else "cold"
    early = 0.7
    if "--early" in sys.argv:
        early = float(sys.argv[sys.argv.index("--early") + 1])
    letter = None
    if "--jump" in sys.argv:
        letter = sys.argv[sys.argv.index("--jump") + 1]

    bench.wake()
    bench.clear_disk_cache()
    bench.start_cold()
    time.sleep(early)
    bench.broadcast("--ez icons true")
    bench.broadcast("--ez icons_reset true")
    time.sleep(0.15)
    bench.open_panel()
    time.sleep(0.15)
    if letter:
        print("jumped:", bench.jump_to_letter(letter))
    else:
        bench.fast_fling_down()
    time.sleep(0.2)
    png = subprocess.run(
        ["adb", "-s", bench.SERIAL, "exec-out", "screencap", "-p"],
        capture_output=True,
    ).stdout
    target = os.path.join("..", "docs", "after-%s.png" % name)
    with open(target, "wb") as handle:
        handle.write(png)
    shot = bench.snapshot()
    for line in shot.get("raw", []):
        print(line)
    print("screenshot %s (%d bytes)" % (target, len(png)))
    return 0


if __name__ == "__main__":
    sys.path.insert(0, "tools")
    sys.exit(main())
