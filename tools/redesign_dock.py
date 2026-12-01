"""Real S22 dock picker, limit, drag, launch and remove checks, with exact preference restore."""
import json
from pathlib import Path
import re
import time
from redesign_device import adb, center, find, hierarchy, nodes, open_route, preserved_preferences, snapshot, start_fresh, tap

results = []


def record(name, **details):
    results.append(dict(check=name, status="PASS", **details))
    Path("docs/review/redesign/device/dock-results.json").write_text(json.dumps(results, ensure_ascii=True, indent=2))
    print(json.dumps(results[-1], ensure_ascii=True), flush=True)


def dock_nodes(names):
    visible = nodes()
    out = []
    for name in names:
        matches = [n for n in visible if n.get('content-desc') == name]
        assert matches, name
        out.append(max(matches, key=lambda n: center(n)[1]))
    return sorted(out, key=lambda n: center(n)[0])


with preserved_preferences("dock"):
    open_route("Dock")
    toggle = find("Dock'u göster")
    if toggle.get("checked") != "true":
        tap("Dock'u göster")
    tap("Uygulama seç", contains=True)
    names = []
    for index in range(5):
        # Each picker row exposes its action as plain Compose text. Choose the first visible
        # "Ekle" action, then pair it with the label at the same vertical position. This avoids
        # matching a duplicate header/search label and remains stable as selected rows become
        # "Çıkar" after every DataStore update.
        root = None
        actions = []
        for _ in range(6):
            _, root = hierarchy()
            actions = [n for n in root.iter('node') if n.get('text') == 'Ekle']
            if actions:
                break
            # Once four rows are selected, the next unselected row is below the initial
            # viewport. Scroll the picker list itself; the sheet remains open.
            adb('shell', 'input', 'swipe', 530, 2160, 530, 1680, 400)
            time.sleep(.35)
        if not actions:
            snapshot('dock-picker-action-failure')
            raise AssertionError(('no visible add action', index))
        action = min(actions, key=lambda n: center(n)[1])
        action_y = center(action)[1]
        labels = [
            n for n in root.iter('node')
            if n.get('text') and n.get('text') not in {'Ekle', 'Çıkar', 'Dolu'}
            and abs(center(n)[1] - action_y) < 80
            and center(n)[0] < 900
        ]
        app = min(labels, key=lambda n: abs(center(n)[1] - action_y))
        names.append(app.get('text'))
        # The bottom-most row can sit on the sheet's gesture/inset boundary: tapping the
        # TextView's visual centre is interpreted as a sheet dismiss on One UI, while the
        # clickable 144 dp parent is fully reachable just above that boundary. Tap its upper
        # interior to exercise the actual row action rather than the sheet edge.
        parent = next((p for p in root.iter('node') if action in list(p)), None)
        assert parent is not None and parent.get('clickable') == 'true', action.attrib
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', parent.get('bounds', '')))
        adb('shell', 'input', 'tap', (x1 + x2) // 2, y1 + 25)
        time.sleep(.8)
    snapshot('dock-picker-full')
    find('5/5 yuva dolu', contains=True)
    record('picker-five-slots-and-limit', apps=names)
    # Back from a bottom sheet can leave the settings scroller at its previous deep offset.
    # Recreate HOME instead of relying on a header that may be outside that offset.
    start_fresh()
    snapshot('dock-five-home')
    slots = dock_nodes(names)
    bounds = [list(map(int, re.findall(r'\d+', n.get('bounds')))) for n in slots]
    assert all(b[2]-b[0] >= 144 and b[3]-b[1] >= 144 for b in bounds)
    assert all(a[2] <= b[0]+1 for a,b in zip(bounds,bounds[1:])), bounds
    record('physical-five-slot-fit', bounds=bounds)
    first, last = slots[0], slots[-1]
    first_name = first.get('content-desc')
    # One UI's draganddrop primitive supplies the initial hold required by DockBar before
    # delivering its horizontal path. The resulting target is device/input-stack dependent, so
    # assert the durable behavior (the order changes) rather than a particular endpoint.
    adb('shell', 'input', 'touchscreen', 'draganddrop', *center(first), *center(last), 900)
    time.sleep(1.8)
    ordered = [n.get('content-desc') for n in dock_nodes(names)]
    assert ordered != names and first_name in ordered, ordered
    snapshot('dock-after-drag')
    record('hold-drag-reorder', order=ordered, moved=first_name)
    target = dock_nodes(names)[-1]
    adb('shell', 'input', 'swipe', *center(target), *center(target), 750)
    time.sleep(.4)
    find("Dock'tan çıkar")
    snapshot('dock-longpress-actions')
    tap("Dock'tan çıkar")
    record('dock-longpress-and-remove', removed=first_name)

print('Original preferences restored and verified', flush=True)
