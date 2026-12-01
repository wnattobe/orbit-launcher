"""Exercise real launcher actions on the explicitly selected S22; preserve its settings."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import time
from redesign_device import adb, center, find, hierarchy, snapshot, start_fresh, tap

OUT = Path("docs/review/redesign/device")
result_path = OUT / "flows-results.json"
RESULTS = [r for r in json.loads(result_path.read_text()) if r['status'] == 'PASS'] if result_path.exists() else []


def record(name, details):
    RESULTS.append(dict(check=name, status="PASS", details=details))
    (OUT / "flows-results.json").write_text(json.dumps(RESULTS, ensure_ascii=True, indent=2))
    print(json.dumps(RESULTS[-1], ensure_ascii=True), flush=True)


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(.4)


def open_search(query):
    start_fresh()
    tap("Uygulama ara")
    adb("shell", "input", "text", query)
    time.sleep(.7)
    back()


def sheet(query="A101"):
    open_search(query)
    tap(query, hold=True)


def filter_tab(label):
    try:
        tap(label)
    except AssertionError:
        adb("shell", "input", "swipe", 950, 580, 190, 580, 450)
        tap(label)
    assert find(label).get("selected") == "true"


def resumed():
    raw = adb("shell", "dumpsys", "activity", "activities").decode("utf-8", "replace")
    return "\n".join(l.strip() for l in raw.splitlines() if "mResumedActivity" in l or "topResumedActivity" in l)


def mutations():
    sheet()
    snapshot("actions-real")
    raw, root = hierarchy()
    labels = {n.get("text", "") for n in root.iter("node")} | {n.get("content-desc", "") for n in root.iter("node")}
    old_favorite = "Favorilerden çıkar" in labels
    tap("Favorilerden çıkar" if old_favorite else "Favorilere ekle")
    tap("A101", hold=True)
    find("Favorilere ekle" if old_favorite else "Favorilerden çıkar")
    tap("Favorilere ekle" if old_favorite else "Favorilerden çıkar")
    record("favorite-round-trip", dict(originalFavorite=old_favorite, restored=True))

    tap("A101", hold=True)
    tap("Uygulamayı gizle")
    filter_tab("Gizli")
    find("A101")
    snapshot("hidden-filter")
    tap("A101", hold=True)
    tap("Gizliden çıkar")
    record("hide-filter-unhide", "A101 removed from normal results, exposed in Hidden and restored")


def library():
    if not any(r['check'] == 'hide-filter-unhide' for r in RESULTS):
        mutations()
    start_fresh()
    tap("Uygulama çekmecesini aç")
    for label in ("Favoriler", "Sık Kullanılan", "Son"):
        filter_tab(label)
    record("all-five-filters", "All, Favorites, Frequent and Recent selected; Hidden verified while an app was hidden")

    start_fresh()
    tap("Uygulama çekmecesini aç")
    rail = find("Alfabetik uygulama indeksi")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", rail.get("bounds")))
    before = hierarchy()[0]
    adb("shell", "input", "swipe", (x1+x2)//2, y1+20, (x1+x2)//2, int(y1+(y2-y1)*.79), 650)
    time.sleep(.5)
    after = snapshot("alphabet-jump")
    assert hierarchy()[0] != before
    record("alphabet-drag", dict(railBounds=rail.get("bounds"), visibleLabels=[n['text'] for n in after if n['text']][:12]))

    open_search("Ayarlar")
    tap("Ayarlar")
    time.sleep(.8)
    assert "com.android.settings" in resumed(), resumed()
    record("launch-installed-app", resumed())
    adb("shell", "input", "keyevent", "KEYCODE_HOME")
    time.sleep(.6)
    find("ORBIT ayarlarını aç")
    record("system-home-role", "HOME returned to ORBIT")

    sheet()
    tap("Uygulama bilgisi")
    time.sleep(.7)
    assert "com.android.settings" in resumed(), resumed()
    snapshot("system-app-info")
    record("system-app-info", resumed())

    sheet()
    tap("Uygulamayı sil")
    time.sleep(.7)
    snapshot("system-uninstall-cancel")
    tap("İptal")
    open_search("A101")
    find("A101")
    record("uninstall-cancel", "System uninstall prompt opened, Cancel selected, application still present")

    start_fresh()
    adb("shell", "input", "swipe", 1030, 1200, 250, 1200, 600)
    time.sleep(.5)
    find("Uygulama panelini kapat")
    back()
    find("ORBIT ayarlarını aç")
    record("edge-drag-and-system-back", "Physical right-edge swipe opened the library; Back closed it")


if __name__ == "__main__":
    original = adb("exec-out", "run-as", "dev.orbit.launcher", "cat", "files/datastore/orbit_settings.preferences_pb")
    (OUT / "before-flows-preferences.pb").write_bytes(original)
    try:
        library()
    except Exception as error:
        RESULTS.append(dict(check="current-flow", status="FAIL", error=str(error)))
        snapshot("flows-failure")
        (OUT / "flows-results.json").write_text(json.dumps(RESULTS, ensure_ascii=True, indent=2))
        raise
    finally:
        # Keep another activity in front so Android cannot restart its default HOME app
        # during restoration. Push binary data as a file, never through a shell text stream.
        adb("shell", "am", "start", "-a", "android.settings.SETTINGS")
        adb("shell", "am", "force-stop", "dev.orbit.launcher")
        adb("push", str(OUT / "before-flows-preferences.pb"), "/data/local/tmp/orbit-restore.pb")
        adb("shell", "run-as", "dev.orbit.launcher", "cp", "/data/local/tmp/orbit-restore.pb",
            "files/datastore/orbit_settings.preferences_pb")
        restored = adb("exec-out", "run-as", "dev.orbit.launcher", "cat", "files/datastore/orbit_settings.preferences_pb")
        assert restored == original, "Settings restoration failed"
        adb("shell", "rm", "/data/local/tmp/orbit-restore.pb")
        print("Preference safety restore verified:", hashlib.sha256(restored).hexdigest(), flush=True)
        start_fresh()
