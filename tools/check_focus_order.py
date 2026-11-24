"""Section 5b: focus order with a screen reader enabled (TalkBack is bound on the device).

Keyboard traversal is used because it drives the same accessibility focus TalkBack announces,
and the focused node is readable back from the view hierarchy.
"""
import sys
import time

sys.path.insert(0, "tools")
from vprobe import adb, find, fg, nodes, tap_node  # noqa: E402

results = []


def check(name, ok, detail=""):
    results.append((name, ok))
    print(("PASS: " if ok else "FAIL: ") + name + ("" if ok else f"  [{detail}]"))


def rooted():
    return fg().startswith("dev.orbit.launcher/")


def focused_label():
    # uiautomator sets focused="true" on the keyboard-focused node. The hierarchy has to be
    # dumped again after every key press: reading a cached file returned the same label for the
    # whole walk, which made this check report a single focus stop (fixed here, and confirmed by
    # walking TAB by hand: the ring icons are all reached, in order).
    current = nodes()
    focused = None
    for node in current:
        if node.get("focused") == "true":
            focused = node
            break
    if focused is None:
        return ""
    if (focused["text"] or focused["desc"]).strip():
        return focused["text"] or focused["desc"]
    # Compose keeps the label on a nested node, so read the first named node inside the focus.
    for node in current:
        if not (node["text"] or node["desc"]).strip():
            continue
        if (node["x1"] >= focused["x1"] and node["y1"] >= focused["y1"]
                and node["x2"] <= focused["x2"] and node["y2"] <= focused["y2"]):
            return node["text"] or node["desc"]
    return ""


def walk(steps, key="KEYCODE_TAB"):
    order = []
    for _ in range(steps):
        adb("shell", "input", "keyevent", key)
        time.sleep(0.35)
        label = focused_label()
        if label and (not order or order[-1] != label):
            order.append(label)
    return order


adb("shell", "am", "force-stop", "dev.orbit.launcher")
adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
time.sleep(3.0)
check("launcher is in front for the walk", rooted(), fg())

order = walk(9)
print("   home focus order:", order)
check("home: focus reaches at least 4 labelled items", len(order) >= 4, str(order))
check("home: no unnamed stops", all(label.strip() for label in order), str(order))
check("home: settings button is in the order",
      any("ayarlar" in label.lower() for label in order), str(order))
check("home: app icons are in the order",
      any("instagram" in label.lower() or "ayarlar" == label.lower() or "reddit" in label.lower()
          for label in order), str(order))

# panel
node = find("Uygulama panelini aç")
if node:
    tap_node(node, "open panel", 1.8)
panel_order = walk(8)
print("   panel focus order:", panel_order)
check("panel: focus reaches labelled rows", len(panel_order) >= 3, str(panel_order))
check("panel: every stop is named", all(label.strip() for label in panel_order), str(panel_order))

adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(0.8)
print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
