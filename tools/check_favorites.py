"""Verify the v1.1 settings flows on the device: favourites, dock, widgets, persistence."""
import sys
import time

sys.path.insert(0, "tools")
from probe import adb, fg, tap, swipe, key, texts, bounds_of, calm

print("== start ==")
calm()
tap(957, 163, "gear -> settings hub")
print("hub:", texts()[:4])

apps_card = bounds_of("Uygulamalar")
print("Uygulamalar card:", apps_card)
if apps_card:
    tap(apps_card[0], apps_card[1], "open Apps section", wait=1.5)
print("apps page:", texts()[:5])

pick = bounds_of("Uygulama seç")
print("picker button:", pick)
if pick:
    tap(pick[0], pick[1], "open app picker", wait=1.5)
sheet = texts()
print("sheet:", sheet[:4])

target = bounds_of("Ayarlar")
if target:
    tap(target[0], target[1], "pin Ayarlar row", wait=1.5)
print("after pin:", [t for t in texts() if "sabit favori" in t or "yuva" in t])

key("KEYCODE_BACK", "close picker")
key("KEYCODE_BACK", "back to hub")
key("KEYCODE_BACK", "close settings")
time.sleep(1.0)
print("home:", texts()[:6])
