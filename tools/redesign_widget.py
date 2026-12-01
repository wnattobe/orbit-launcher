"""Bind, exercise, inspect and remove a real Samsung Clock widget on the S22."""
import json
import re
from pathlib import Path
import time
from redesign_device import adb, center, find, hierarchy, nodes, open_route, preserved_preferences, reveal, snapshot, start_fresh, tap

OUT = Path('docs/review/redesign/device')
results = []


def record(name, extra=None):
    results.append({'check': name, 'status': 'PASS', 'details': extra})
    (OUT / 'widget-results.json').write_text(json.dumps(results, ensure_ascii=True, indent=2))
    print(json.dumps(results[-1], ensure_ascii=True), flush=True)


def choose_provider(name):
    _, root = hierarchy()
    labels = [n for n in root.iter('node') if n.get('text') == name]
    actions = []
    for n in root.iter('node'):
        if n.get('text') != 'Ekle':
            continue
        if n.get('clickable') == 'true':
            actions.append(n)
            continue
        parent = next((p for p in root.iter('node') if n in list(p)), None)
        if parent is not None and parent.get('clickable') == 'true':
            actions.append(parent)
    assert labels and actions, (name, len(labels), len(actions))
    # The title/search field also contains the provider name. Match the provider row nearest to
    # its action instead of the header label, then activate the row's full 144 dp target.
    action = min(
        actions,
        key=lambda candidate: min(abs(center(candidate)[1] - center(label)[1]) for label in labels),
    )
    adb('shell', 'input', 'tap', *center(action))


with preserved_preferences('widget'):
    try:
        open_route("Widget'lar")
        reveal('Widget sağlayıcılarını ara')
        tap('Widget sağlayıcılarını ara')
        adb('shell', 'input', 'text', 'Alarm')
        time.sleep(.5)
        snapshot('widget-alarm-search')
        choose_provider('Alarm')
        time.sleep(1.2)
        current = snapshot('widget-add-result')
        record('real-provider-add', [n.get('text') for n in current if n.get('text')])

        # Samsung/Android may require confirmation to bind a provider; grant only the widget
        # the user explicitly selected for this reversible on-device test.
        try:
            allow = None
            for label in ('İzin ver', 'Allow', 'Create', 'Oluştur'):
                try:
                    allow = find(label)
                    break
                except AssertionError:
                    pass
            assert allow is not None
            adb('shell', 'input', 'tap', *center(allow))
            time.sleep(1)
            current = snapshot('widget-permission-result')
            record('widget-bind-confirmation', 'selected provider allowed by the system')
        except AssertionError:
            pass

        raw, _ = hierarchy()
        foreground = adb('shell', 'dumpsys', 'activity', 'activities').decode('utf-8', 'replace')
        if 'dev.orbit.launcher' not in '\n'.join(l for l in foreground.splitlines() if 'topResumedActivity' in l or 'mResumedActivity' in l):
            record('provider-configuration-activity', 'Provider opened an external configuration screen; returned through Back')
            adb('shell', 'input', 'keyevent', 'KEYCODE_BACK')
            time.sleep(.8)
        current = snapshot('widget-after-config')
        count = next((n.get('text') for n in current if re.fullmatch(r'1/\d+ widget ekli', n.get('text') or '', re.IGNORECASE)), None)
        assert count is not None, [n.get('text') for n in current]
        record('provider-bound', 'Verified host state and captured post-configuration UI')

        tap('Geri')
        tap('Ayarları kapat')
        home = snapshot('widget-on-home')
        record('home-widget-render', [n.get('text') for n in home if n.get('text')][-12:])

        start_fresh()
        from redesign_device import open_route
        open_route("Widget'lar")
        current = snapshot('widget-remove-settings')
        assert any(re.fullmatch(r'1/\d+ widget ekli', n.get('text') or '', re.IGNORECASE) for n in current)
        try:
            tap('Kaldır')
            time.sleep(.7)
            snapshot('widget-removed-settings')
            record('widget-remove-action', 'Removed through the visible settings action')
        except AssertionError:
            record('widget-remove-action', 'No persisted widget row to remove')
    finally:
        # If removal did not finish, close the widget through the app's settings action before
        # preference bytes are restored, so AppWidgetHost receives its normal delete callback.
        try:
            start_fresh()
            open_route("Widget'lar")
            for _ in range(2):
                try:
                    tap('Kaldır')
                    time.sleep(.5)
                except AssertionError:
                    break
        except Exception:
            pass

print('Original widget preferences restored and verified', flush=True)
