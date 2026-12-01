"""Capture and physically scroll every settings destination on the S22."""
import json
from pathlib import Path
import time
from redesign_device import adb, find, open_route, snapshot, tap

ROUTES = [
    ("appearance", "Görünüm"), ("wallpaper", "Duvar Kağıdı Görünümü"),
    ("orbit", "Yörünge"), ("apps", "Uygulamalar"), ("dock", "Dock"),
    ("widgets", "Widget'lar"), ("animations", "Animasyonlar"),
    ("gestures", "Hareketler"), ("default-home", "Varsayılan Ana Ekran"),
    ("about", "ORBIT Hakkında"),
]
result_path = Path("docs/review/redesign/device/routes-results.json")
results = json.loads(result_path.read_text()) if result_path.exists() else []
for name, title in ROUTES:
    if any(r['route'] == name and r['status'] == 'PASS' for r in results):
        continue
    try:
        open_route(title)
        first = snapshot(name + "-top")
        back_bounds = find("Geri").get("bounds")
        pages = [first]
        for index in range(7):
            adb("shell", "input", "swipe", 520, 1900, 520, 800, 380)
            time.sleep(0.2)
            page = snapshot(name + f"-scroll-{index + 1}")
            assert find("Geri").get("bounds") == back_bounds, "Back control moved with content"
            pages.append(page)
            if [n['text'] for n in page] == [n['text'] for n in pages[-2]]:
                break
        tap("Geri")
        find("Ayarları kapat")
        results.append(dict(route=name, status="PASS", captures=len(pages), pinnedBack=True))
        print(json.dumps(results[-1]), flush=True)
    except Exception as error:
        snapshot(name + "-failure")
        results.append(dict(route=name, status="FAIL", error=str(error)))
        print(json.dumps(results[-1]), flush=True)
        raise
    finally:
        result_path.write_text(json.dumps(results, ensure_ascii=True, indent=2))
tap("Ayarları kapat")
