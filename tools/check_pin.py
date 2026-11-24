"""Verify the v1.1 orbit placement flows: pin a favourite, reorder it, see it on the dial."""
import sys
import time

sys.path.insert(0, "tools")
from probe import adb, fg, tap, swipe, key, texts, bounds_of, calm

calm()
# Start from a known screen: a fresh activity means the settings overlay is closed.
adb("shell", "am", "force-stop", "dev.orbit.launcher")
adb("shell", "am", "start", "-n", "dev.orbit.launcher/.MainActivity")
time.sleep(2.5)
tap(957, 163, "gear -> settings hub")

card = bounds_of("Uygulamalar")
tap(card[0], card[1], "open Apps section", wait=1.5)

target = None
for attempt in range(6):
    target = bounds_of("Uygulama seç", contains=True)
    if target:
        break
    swipe(540, 1800, 540, 1200, 350, "scroll apps page")

print("picker button:", target)
tap(target[0], target[1], "open app picker", wait=1.5)
print("sheet titles:", texts()[:3])

row = bounds_of("Ayarlar")
if row is None:
    swipe(540, 1800, 540, 1400, 350, "scroll sheet")
    row = bounds_of("Ayarlar")
print("row:", row)
tap(row[0], row[1], "pin Ayarlar", wait=1.5)

key("KEYCODE_BACK", "close picker")
print("slots:", [t for t in texts() if "yuva" in t][:2])
