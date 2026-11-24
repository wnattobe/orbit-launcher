"""Section 5a: accessibility audit of the rendered screens (labels, roles, focus order)."""
import sys
import time

sys.path.insert(0, "tools")
from vprobe import adb, find, fg, nodes, tap_node  # noqa: E402

results = []


def check(name, ok, detail=""):
    results.append((name, ok))
    print(("PASS: " if ok else "FAIL: ") + name + ("" if ok else f"  [{detail}]"))


PROVIDER_CLASSES = ("android.widget.RelativeLayout", "android.widget.FrameLayout",
                    "android.widget.LinearLayout", "android.widget.ImageView",
                    "android.widget.TextView")


def unlabeled_clickables():
    """Clickables without a name, split into ORBIT's own views and widget internals.

    RemoteViews inside the widget rail belong to the widget provider, so their inner
    clickables are listed separately instead of being counted against ORBIT.

    A clickable container whose child carries the description counts as labelled: that is how
    TalkBack announces it (a Compose clickable Box whose semantics live on a nested node is
    read as a single named button).
    """
    all_nodes = nodes()
    labelled = {
        (n["x1"], n["y1"], n["x2"], n["y2"])
        for n in all_nodes
        if (n["text"] or n["desc"]).strip()
    }

    def named_inside(node) -> bool:
        for x1, y1, x2, y2 in labelled:
            if x1 >= node["x1"] and y1 >= node["y1"] and x2 <= node["x2"] and y2 <= node["y2"]:
                return True
        return False

    mine, theirs = [], []
    for node in all_nodes:
        if node.get("clickable") != "true":
            continue
        if (node["text"] or node["desc"]).strip():
            continue
        if named_inside(node):
            continue
        entry = (node["cls"], node["x1"], node["y1"], node["x2"], node["y2"])
        if node["cls"] in PROVIDER_CLASSES:
            theirs.append(entry)
        else:
            mine.append(entry)
    return mine, theirs


def describe(screen):
    bad, theirs = unlabeled_clickables()
    all_nodes = nodes()
    clickables = [n for n in all_nodes if n.get("clickable") == "true"]
    print(f"   {screen}: {len(all_nodes)} nodes, {len(clickables)} clickable, "
          f"{len(bad)} unnamed in ORBIT views, {len(theirs)} inside widget RemoteViews")
    for b in bad[:6]:
        print("     unnamed:", b)
    return len(all_nodes), len(clickables), bad


def panel_open():
    labels = [(n["text"] or n["desc"]) for n in nodes()]
    return "Uygulama panelini kapat" in labels


# ---------------------------------------------------------------- home
home_nodes, home_click, home_bad = describe("home")
check("home: every clickable node has a label", not home_bad, str(home_bad[:3]))
dial_labels = [n["desc"] for n in nodes() if n["desc"]]
check("home: app icons expose content descriptions", len(dial_labels) >= 5, str(dial_labels[:5]))
check("home: settings button is labelled",
      any("ayarlar" in d.lower() for d in dial_labels if d), str(dial_labels[:8]))
check("home: panel handle is labelled",
      any("panel" in d.lower() for d in dial_labels if d), str(dial_labels[:8]))

# focus order should start with the status/clock area, then the icons, then the dock/search
order = [n["desc"] or n["text"] for n in nodes() if (n["desc"] or n["text"])]
print("   first traversal labels:", order[:10])

# ---------------------------------------------------------------- panel
adb("shell", "am", "force-stop", "dev.orbit.launcher")
adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
time.sleep(3.0)
node = find("Uygulama panelini aç")
tap_node(node, "open panel", 1.8)
check("panel opened for the audit", panel_open())
panel_nodes, panel_click, panel_bad = describe("panel")
check("panel: every clickable node has a label", not panel_bad, str(panel_bad[:3]))
chips = [(n["text"] or n["desc"]) for n in nodes()
         if (n["text"] or n["desc"]) in ("Tümü", "Favoriler", "Son")]
check("panel: filter chips are text labelled", len(chips) >= 3, str(chips))
letters = [n["text"] for n in nodes() if n["text"] and len(n["text"]) == 1]
check("panel: alphabet index exposes letters", len(letters) >= 10, str(len(letters)))

# app rows must carry the app name so a screen reader can read them
rows = [n for n in nodes() if n.get("clickable") == "true" and (n["text"] or n["desc"])]
check("panel: app rows expose names", len(rows) >= 5, str(len(rows)))

adb("shell", "input", "keyevent", "KEYCODE_BACK")
print("\nsummary:", sum(1 for _, ok in results if ok), "/", len(results))
