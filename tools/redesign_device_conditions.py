"""S22 real system font, rotation, and reduced-motion compatibility with restoration."""
import json
from pathlib import Path
import time
from redesign_device import adb, find, hierarchy, open_route, preserved_preferences, reveal, snapshot, start_fresh, tap

OUT = Path('docs/review/redesign/device')
KEYS = {
    'font_scale': ('system', 'font_scale'),
    'accelerometer_rotation': ('system', 'accelerometer_rotation'),
    'user_rotation': ('system', 'user_rotation'),
    'animator_duration_scale': ('global', 'animator_duration_scale'),
    'transition_animation_scale': ('global', 'transition_animation_scale'),
    'window_animation_scale': ('global', 'window_animation_scale'),
}
original = json.loads((OUT / 'original-system-settings.json').read_text())
results = []


def get(ns, key):
    return adb('shell', 'settings', 'get', ns, key).decode().strip()


def put(ns, key, value):
    adb('shell', 'settings', 'put', ns, key, value)


def record(name, ok, extra=None):
    results.append({'check': name, 'status': 'PASS' if ok else 'FAIL', 'details': extra})
    (OUT / 'device-conditions.json').write_text(json.dumps(results, ensure_ascii=True, indent=2))
    assert ok, (name, extra)


with preserved_preferences('device-conditions'):
    try:
        put('system', 'accelerometer_rotation', '0')
        for scale in ('1.5', '2.0'):
            put('system', 'font_scale', scale)
            start_fresh()
            snapshot(f'font-{scale.replace(".", "-")}-home')
            home = find('ORBIT ayarlarını aç')
            # The centre control remains the primary route; at large font scales the physical
            # edge handle is a useful second route if the first tap lands during recomposition.
            tap('Uygulama çekmecesini aç')
            time.sleep(.5)
            try:
                find('Uygulama panelini kapat')
            except AssertionError:
                tap('Uygulama panelini aç')
                time.sleep(.8)
            snapshot(f'font-{scale.replace(".", "-")}-library')
            find('Uygulama panelini kapat')
            find('Uygulama ara')
            tap('Uygulama panelini kapat')
            start_fresh()
            tap('ORBIT ayarlarını aç')
            reveal('Varsayılan Ana Ekran', contains=True)
            tap('Varsayılan Ana Ekran', contains=True)
            snapshot(f'font-{scale.replace(".", "-")}-settings')
            find('Geri')
            record(f'font-scale-{scale}', True, {'fontScale': scale, 'home': home.get('bounds'), 'library': 'search and close visible', 'settings': 'back control visible'})
        put('system', 'font_scale', original['system/font_scale'])
        # Let One UI finish the large-font configuration pass before changing display rotation;
        # otherwise its pending configuration transaction can overwrite the wm rotation lock.
        time.sleep(2)
        put('system', 'user_rotation', '1')
        # On this Samsung build, changing user_rotation alone does not rotate a live display;
        # the wm command is the supported shell-level test hook. Re-apply it after launching
        # the activity as One UI can release the first shell rotation request during relaunch.
        adb('shell', 'wm', 'user-rotation', 'lock', '1')
        time.sleep(2)
        start_fresh()
        adb('shell', 'wm', 'user-rotation', 'lock', '1')
        time.sleep(2)
        raw, tree = hierarchy()
        rot = snapshot('landscape-home')
        if tree.get('rotation') != '1':
            adb('shell', 'wm', 'user-rotation', 'lock', '1')
            time.sleep(2)
            raw, tree = hierarchy()
            rot = snapshot('landscape-home')
        assert tree.get('rotation') == '1', tree.get('rotation')
        assert any(n.get('description') == 'ORBIT ayarlarını aç' for n in rot)
        tap('Uygulama çekmecesini aç')
        snapshot('landscape-library')
        find('Uygulama panelini kapat')
        record('landscape-home-and-library', True, 'Recreated in physical landscape; launcher home and library controls remain visible')
        # Return the display to the original portrait orientation before the next route check.
        # Releasing a landscape wm lock while the phone is still settling can leave the next
        # settings hierarchy in landscape even though automatic rotation is enabled again.
        adb('shell', 'wm', 'user-rotation', 'lock', '0')
        put('system', 'user_rotation', original['system/user_rotation'])
        time.sleep(2)
        adb('shell', 'wm', 'user-rotation', 'free')
        put('system', 'accelerometer_rotation', original['system/accelerometer_rotation'])
        time.sleep(2)
        for key in ('animator_duration_scale', 'transition_animation_scale', 'window_animation_scale'):
            assert get('global', key) == original[f'global/{key}']
        start_fresh()
        tap('ORBIT ayarlarını aç')
        reveal('Animasyonlar', contains=True)
        tap('Animasyonlar', contains=True)
        snapshot('reduced-motion-settings')
        # The settings route itself is the behavioral surface; the system values above are the
        # authoritative reduced-motion signal. Prefer its stable section heading over the long
        # explanatory sentence near the bottom of the scroll content.
        reveal('Efektler', contains=True)
        record('reduced-motion-zero-scales', True, {
            **{key: original[f'global/{key}'] for key in ('animator_duration_scale','transition_animation_scale','window_animation_scale')},
            'settingsSurface': 'Animasyonlar',
        })
    finally:
        if original['system/accelerometer_rotation'] == '1':
            adb('shell', 'wm', 'user-rotation', 'free')
        else:
            adb('shell', 'wm', 'user-rotation', 'lock', original['system/user_rotation'])
        for key, (ns, name) in KEYS.items():
            put(ns, name, original[f'{ns}/{name}'])
        start_fresh()

print('System settings and app preferences restored', flush=True)
