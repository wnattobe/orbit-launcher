"""Robust helpers for the V1.1 validation pass: find nodes by text OR content-desc."""
import re
import sys
import time

sys.path.insert(0, "tools")
from probe import adb, tap  # noqa: E402


def nodes():
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    out = []
    for chunk in xml.split("<node"):
        if 'bounds="' not in chunk:
            continue
        raw = chunk.split('bounds="')[1].split('"')[0]
        try:
            nums = [int(v) for v in raw.replace("][", ",").strip("[]").split(",")]
        except ValueError:
            continue
        if nums[2] <= nums[0] or nums[3] <= nums[1]:
            continue
        text = chunk.split('text="')[1].split('"')[0] if 'text="' in chunk else ""
        desc = chunk.split('content-desc="')[1].split('"')[0] if 'content-desc="' in chunk else ""
        cls = chunk.split('class="')[1].split('"')[0] if 'class="' in chunk else ""
        clickable = 'clickable="true"' in chunk.split("bounds=")[0]
        focusable = 'focusable="true"' in chunk.split("bounds=")[0]
        focused = 'focused="true"' in chunk.split("bounds=")[0]
        out.append(
            {
                "text": text,
                "desc": desc,
                "cls": cls,
                "clickable": "true" if clickable else "false",
                "focusable": "true" if focusable else "false",
                "focused": "true" if focused else "false",
                "raw": raw,
                "cx": (nums[0] + nums[2]) // 2,
                "cy": (nums[1] + nums[3]) // 2,
                "x1": nums[0],
                "y1": nums[1],
                "x2": nums[2],
                "y2": nums[3],
            }
        )
    return out


def find(label, tries=3):
    """First node whose text or content-desc equals/contains label."""
    for _ in range(tries):
        for node in nodes():
            if label and (node["text"] == label or node["desc"] == label):
                return node
        time.sleep(0.6)
    for _ in range(2):
        for node in nodes():
            if label and (label in node["text"] or label in node["desc"]):
                return node
        time.sleep(0.6)
    return None


def fg():
    out = adb("shell", "dumpsys", "window")
    m = re.search(r"mCurrentFocus=Window\{\S+ \S+ (\S+)/(\S+)\}", out)
    return f"{m.group(1)}/{m.group(2)}" if m else out.strip().splitlines()[0]


def tap_node(node, label, wait=1.2):
    return tap(node["cx"], node["cy"], label, wait)


def tap_text(label, wait=1.2, tries=3):
    node = find(label, tries=tries)
    if not node:
        print(f"{label:30s} -> NOT FOUND")
        return False
    tap(node["cx"], node["cy"], label, wait)
    return True


def long_press(x, y, hold_ms=1500, wait=1.8):
    """A stationary swipe is the only press the input injector reliably turns into a long press."""
    adb("shell", "input", "swipe", str(x), str(y), str(x), str(y), str(int(hold_ms)))
    time.sleep(wait)


def drag(x1, y1, x2, y2, hold_ms=900, steps=10, wait=1.4):
    adb("shell", "input", "motionevent", "DOWN", str(x1), str(y1))
    time.sleep(hold_ms / 1000.0)
    for i in range(1, steps + 1):
        x = int(x1 + (x2 - x1) * i / steps)
        y = int(y1 + (y2 - y1) * i / steps)
        adb("shell", "input", "motionevent", "MOVE", str(x), str(y))
        time.sleep(0.05)
    adb("shell", "input", "motionevent", "UP", str(x2), str(y2))
    time.sleep(wait)
